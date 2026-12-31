package com.linkproject.link.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.link.entity.Link;
import com.linkproject.link.exception.LinkErrorCode;
import com.linkproject.link.repository.LinkRepository;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

/**
 * 이슈 #110: 같은 링크의 복구와 영구 삭제가 겹치면 하나만 성공하고, 복구한 링크는 지워지지 않는다.
 * 여러 스레드가 커밋된 데이터를 봐야 해서 테스트 트랜잭션 없이 돌리고 끝나면 지운다.
 */
@SpringBootTest
class TrashDeleteConcurrencyTest {

	private static final int ROUNDS = 30;

	@Autowired
	private TrashService trashService;

	@Autowired
	private LinkService linkService;

	@Autowired
	private LinkRepository linkRepository;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private MemberRepository memberRepository;

	private Member me;
	private Collection study;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "민지"));
		study = collectionRepository.save(Collection.create(me, "개발 공부"));
	}

	@AfterEach
	void tearDown() {
		linkRepository.deleteAllInBatch();
		collectionRepository.deleteAllInBatch();
		memberRepository.deleteAllInBatch();
	}

	@Test
	void 복구와_영구_삭제가_겹치면_하나만_성공한다() throws Exception {
		for (int round = 0; round < ROUNDS; round++) {
			List<Long> ids = List.of(saveTrash());

			List<Boolean> results = runTogether(
				() -> succeeds(() -> trashService.restore(me.getId(), ids)),
				() -> succeeds(() -> trashService.delete(me.getId(), ids)));

			assertThat(results).containsOnlyOnce(true);
			assertThat(linkRepository.existsById(ids.getFirst())).isEqualTo(results.getFirst());
		}
	}

	@Test
	void 복구와_비우기가_겹쳐도_복구한_링크는_남는다() throws Exception {
		for (int round = 0; round < ROUNDS; round++) {
			List<Long> ids = List.of(saveTrash());

			List<Boolean> results = runTogether(
				() -> succeeds(() -> trashService.restore(me.getId(), ids)),
				() -> succeeds(() -> trashService.empty(me.getId())));

			assertThat(results.getLast()).isTrue();
			assertThat(linkRepository.existsById(ids.getFirst())).isEqualTo(results.getFirst());
		}
	}

	private Long saveTrash() {
		Long linkId = linkRepository.save(Link.create(me, study, "https://spring.io/blog", "제목", null)).getId();
		linkService.delete(me.getId(), linkId);
		return linkId;
	}

	private static List<Boolean> runTogether(Callable<Boolean> first, Callable<Boolean> second) throws Exception {
		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			List<Future<Boolean>> results = executor.invokeAll(List.of(first, second));
			return List.of(results.getFirst().get(), results.getLast().get());
		}
	}

	/** 성공하면 true, 다른 요청이 먼저 처리해 40430이면 false. 다른 예외는 그대로 던져 테스트가 실패하게 한다. */
	private static boolean succeeds(Runnable action) {
		try {
			action.run();
			return true;
		} catch (BusinessException exception) {
			assertThat(exception.getErrorCode()).isEqualTo(LinkErrorCode.LINK_NOT_FOUND);
			return false;
		}
	}
}
