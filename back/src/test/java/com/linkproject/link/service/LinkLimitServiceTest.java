package com.linkproject.link.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.entity.Link;
import com.linkproject.link.exception.LinkErrorCode;
import com.linkproject.link.repository.LinkRepository;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

import jakarta.persistence.EntityManager;

/**
 * 이슈 #96 완료 조건: 서랍 100개·미분류 500개까지, 넘으면 40932. 휴지통은 세지 않고, 동시에 저장해도 넘지 않는다.
 * 여러 스레드가 커밋된 데이터를 봐야 해서 테스트 트랜잭션 없이 돌리고, 끝나면 만든 데이터를 지운다.
 */
@SpringBootTest
class LinkLimitServiceTest {

	@Autowired
	private LinkLimitService linkLimitService;

	@Autowired
	private LinkService linkService;

	@Autowired
	private TrashService trashService;

	@Autowired
	private LinkRepository linkRepository;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@Autowired
	private EntityManager entityManager;

	private Member me;
	private Collection defaultCollection;
	private Collection collection;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("limit@test.com", "{bcrypt}hash", "민지"));
		defaultCollection = collectionRepository.save(Collection.createDefault(me));
		collection = collectionRepository.save(Collection.create(me, "개발 공부"));
	}

	@AfterEach
	void tearDown() {
		execute("delete from link where member_id = :memberId");
		collectionRepository.deleteAll(List.of(defaultCollection, collection));
		memberRepository.delete(me);
	}

	@Test
	void 서랍에는_100개까지_담을_수_있다() {
		fill(collection, 99);

		assertThatCode(() -> check(collection, 1)).doesNotThrowAnyException();
		assertLimitExceeded(() -> check(collection, 2));
	}

	@Test
	void 미분류_서랍에는_500개까지_담을_수_있다() {
		fill(defaultCollection, 499);

		assertThatCode(() -> check(defaultCollection, 1)).doesNotThrowAnyException();
		assertLimitExceeded(() -> check(defaultCollection, 2));
	}

	@Test
	void 휴지통에_있는_링크는_세지_않는다() {
		fill(collection, 100);
		execute("update link set deleted_at = current_timestamp where member_id = :memberId");

		assertThatCode(() -> check(collection, 100)).doesNotThrowAnyException();
	}

	@Test
	void 가득_찬_서랍에_링크를_추가하면_개수_제한_에러다() {
		fill(collection, 100);

		assertLimitExceeded(() -> linkService.create(me.getId(),
			new LinkCreateRequest("https://spring.io/blog", null, null, collection.getId(), null)));
	}

	@Test
	void 동시에_저장해도_100개를_넘지_않는다() throws Exception {
		fill(collection, 95);
		Callable<Boolean> saveOne = () -> {
			try {
				transactionTemplate.executeWithoutResult(status -> {
					Collection locked = linkLimitService.lockAndCheck(me.getId(), collection.getId(), 1);
					linkRepository.save(newLink(locked, 1000));
				});
				return true;
			} catch (BusinessException exception) {
				return false;
			}
		};

		int saved = 0;
		try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
			List<Callable<Boolean>> requests = Collections.nCopies(10, saveOne);
			for (Future<Boolean> result : executor.invokeAll(requests)) {
				saved += result.get() ? 1 : 0;
			}
		}

		assertThat(saved).isEqualTo(5);
		assertThat(linkRepository.countActiveByCollectionId(collection.getId())).isEqualTo(100);
	}

	@Test
	void 같은_이동_요청이_동시에_두_번_와도_둘_다_성공한다() throws Exception {
		fill(collection, 99);
		Long linkId = linkRepository.save(newLink(defaultCollection, 1000)).getId();

		runTogether(() -> linkService.bulkMove(me.getId(), List.of(linkId), collection.getId()));

		assertThat(linkRepository.countActiveByCollectionId(collection.getId())).isEqualTo(100);
	}

	@Test
	void 같은_복구_요청이_동시에_두_번_와도_둘_다_성공한다() throws Exception {
		fill(collection, 99);
		Link link = newLink(collection, 1000);
		link.moveToTrash(LocalDateTime.now());
		Long linkId = linkRepository.save(link).getId();

		runTogether(() -> trashService.restore(me.getId(), List.of(linkId)));

		assertThat(linkRepository.countActiveByCollectionId(collection.getId())).isEqualTo(100);
	}

	/** 첫 요청이 서랍을 잠근 채 커밋하지 않은 동안 같은 요청을 한 번 더 보낸다. 하나라도 실패하면 예외를 던진다. */
	private void runTogether(Runnable request) throws Exception {
		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			Future<?> second = transactionTemplate.execute(status -> {
				request.run();
				entityManager.flush();
				Future<?> waiting = executor.submit(request);
				sleep();
				return waiting;
			});
			second.get();
		}
	}

	/** 두 번째 요청이 링크를 읽고 서랍 잠금을 기다릴 때까지 기다린다. */
	private void sleep() {
		try {
			Thread.sleep(300);
		} catch (InterruptedException exception) {
			throw new IllegalStateException(exception);
		}
	}

	private void check(Collection target, int adding) {
		transactionTemplate.executeWithoutResult(
			status -> linkLimitService.lockAndCheck(me.getId(), target.getId(), adding));
	}

	private void fill(Collection target, int count) {
		linkRepository.saveAll(IntStream.range(0, count).mapToObj(i -> newLink(target, i)).toList());
	}

	private Link newLink(Collection target, int number) {
		return Link.create(me, target, "https://example.com/" + number, null, null);
	}

	private void execute(String sql) {
		transactionTemplate.executeWithoutResult(status -> entityManager.createNativeQuery(sql)
			.setParameter("memberId", me.getId()).executeUpdate());
	}

	private void assertLimitExceeded(Runnable action) {
		assertThatThrownBy(action::run)
			.isInstanceOf(BusinessException.class)
			.extracting(exception -> ((BusinessException)exception).getErrorCode())
			.isEqualTo(LinkErrorCode.LINK_LIMIT_EXCEEDED);
	}
}
