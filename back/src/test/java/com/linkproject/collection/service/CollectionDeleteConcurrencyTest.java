package com.linkproject.collection.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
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

import com.linkproject.collection.dto.CollectionCreateRequest;
import com.linkproject.collection.dto.LinkAction;
import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.exception.CollectionErrorCode;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.link.dto.LinkUpdateRequest;
import com.linkproject.link.entity.Link;
import com.linkproject.link.repository.LinkRepository;
import com.linkproject.link.service.LinkService;
import com.linkproject.link.service.TrashService;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

/**
 * 이슈 #23: 서랍을 지우는 동안 링크를 넣거나 복구하거나 조회·수정하거나, 서랍을 한 번 더 지워도 서버 오류가 나지 않고 링크를 잃지 않는다.
 * 여러 스레드가 커밋된 데이터를 봐야 해서 테스트 트랜잭션 없이 돌리고 끝나면 지운다.
 */
@SpringBootTest
class CollectionDeleteConcurrencyTest {

	private static final int ROUNDS = 20;

	@Autowired
	private CollectionDeleteService collectionDeleteService;

	@Autowired
	private CollectionService collectionService;

	@Autowired
	private LinkService linkService;

	@Autowired
	private TrashService trashService;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private LinkRepository linkRepository;

	@Autowired
	private MemberRepository memberRepository;

	private Member me;
	private Long defaultId;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "채운"));
		defaultId = collectionService.createDefaultCollection(me);
	}

	@AfterEach
	void tearDown() {
		linkRepository.deleteAllInBatch();
		collectionRepository.deleteAllInBatch();
		memberRepository.deleteAllInBatch();
	}

	@Test
	void 지우는_동안_링크를_넣거나_복구해도_링크를_잃지_않는다() throws Exception {
		for (int round = 0; round < ROUNDS; round++) {
			Long collectionId = collectionService.create(me.getId(), new CollectionCreateRequest("서랍 " + round, null))
					.collectionId();
			Long moving = save(defaultId);
			Long trashed = save(collectionId);
			Long inside = save(collectionId);
			linkService.delete(me.getId(), trashed);
			LinkAction linkAction = round % 2 == 0 ? LinkAction.MOVE : LinkAction.DELETE;

			List<Boolean> results = runTogether(List.of(
					() -> succeeds(() -> collectionDeleteService.delete(me.getId(), collectionId, linkAction)),
					() -> succeeds(() -> linkService.update(me.getId(), moving,
							new LinkUpdateRequest(null, null, null, collectionId, null, null))),
					() -> succeeds(() -> trashService.restore(me.getId(), List.of(trashed)))));

			assertThat(results.getFirst()).isTrue();
			assertThat(collectionRepository.existsById(collectionId)).isFalse();
			assertThat(linkRepository.findAllById(List.of(moving, trashed, inside)))
					.extracting(Link::getCollectionId).containsExactly(defaultId, defaultId, defaultId);
		}
	}

	/** 링크를 읽은 뒤 서랍 이름을 따로 읽으면, 그 사이 서랍이 지워졌을 때 서버 오류가 난다. */
	@Test
	void 지우는_동안_그_안의_링크를_보거나_수정해도_모두_성공한다() throws Exception {
		for (int round = 0; round < ROUNDS; round++) {
			Long collectionId = collectionService.create(me.getId(), new CollectionCreateRequest("서랍 " + round, null))
					.collectionId();
			Long linkId = save(collectionId);

			assertThat(runTogether(List.of(
					() -> succeeds(() -> collectionDeleteService.delete(me.getId(), collectionId, LinkAction.MOVE)),
					() -> succeeds(() -> repeat(() -> linkService.getLink(me.getId(), linkId))),
					() -> succeeds(() -> repeat(() -> linkService.update(me.getId(), linkId,
							new LinkUpdateRequest(null, null, "메모", null, null, null))))))).containsOnly(true);
		}
	}

	@Test
	void 같은_서랍을_동시에_두_번_지우면_하나만_성공한다() throws Exception {
		for (int round = 0; round < ROUNDS; round++) {
			Long collectionId = collectionService.create(me.getId(), new CollectionCreateRequest("서랍 " + round, null))
					.collectionId();
			save(collectionId);
			Callable<Boolean> delete = () -> succeeds(
					() -> collectionDeleteService.delete(me.getId(), collectionId, LinkAction.DELETE));

			assertThat(runTogether(List.of(delete, delete))).containsOnlyOnce(true);
		}
	}

	private Long save(Long collectionId) {
		Collection collection = collectionRepository.findById(collectionId).orElseThrow();
		return linkRepository.save(Link.create(me, collection, "https://spring.io/blog", null, null)).getId();
	}

	/** 서랍이 지워지는 순간과 겹치도록 여러 번 부른다. */
	private static void repeat(Runnable action) {
		for (int i = 0; i < 15; i++) {
			action.run();
		}
	}

	private static List<Boolean> runTogether(List<Callable<Boolean>> actions) throws Exception {
		try (ExecutorService executor = Executors.newFixedThreadPool(actions.size())) {
			List<Boolean> results = new ArrayList<>();
			for (Future<Boolean> result : executor.invokeAll(actions)) {
				results.add(result.get());
			}
			return results;
		}
	}

	/** 성공하면 true, 서랍이 먼저 지워졌으면 false. 다른 예외는 그대로 던져 테스트가 실패하게 한다. */
	private static boolean succeeds(Runnable action) {
		try {
			action.run();
			return true;
		} catch (BusinessException exception) {
			assertThat(exception.getErrorCode()).isEqualTo(CollectionErrorCode.COLLECTION_NOT_FOUND);
			return false;
		}
	}
}
