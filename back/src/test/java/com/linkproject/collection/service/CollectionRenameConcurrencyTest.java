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
import com.linkproject.collection.dto.CollectionDetailResponse;
import com.linkproject.collection.dto.CollectionUpdateRequest;
import com.linkproject.collection.exception.CollectionErrorCode;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.entity.Color;
import com.linkproject.global.error.BusinessException;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

/**
 * 이슈 #21: 같은 이름으로 만들거나 바꾸는 요청이 동시에 와도 하나만 성공하고 나머지는 서버 오류가 아니라 40920이다.
 * 이름과 색상을 동시에 바꾸면 둘 다 남는다.
 * 여러 스레드가 커밋된 데이터를 봐야 해서 테스트 트랜잭션 없이 돌리고 끝나면 지운다.
 */
@SpringBootTest
class CollectionRenameConcurrencyTest {

	private static final int ROUNDS = 10;

	@Autowired
	private CollectionService collectionService;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private MemberRepository memberRepository;

	private Member me;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "채운"));
		collectionService.createDefaultCollection(me);
	}

	@AfterEach
	void tearDown() {
		collectionRepository.deleteAllInBatch();
		memberRepository.deleteAllInBatch();
	}

	@Test
	void 같은_이름으로_동시에_만들거나_바꾸면_하나만_성공한다() throws Exception {
		Long first = create("첫째");
		Long second = create("둘째");

		for (int round = 0; round < ROUNDS; round++) {
			String name = "같은 이름 " + round;
			List<Callable<Boolean>> actions = List.of(
					() -> succeeds(() -> rename(first, name)),
					() -> succeeds(() -> rename(second, name)),
					() -> succeeds(() -> create(name)));

			assertThat(runTogether(actions)).containsOnlyOnce(true);
		}
	}

	@Test
	void 이름과_색상을_동시에_바꾸면_둘_다_남는다() throws Exception {
		Long collectionId = create("개발 공부");

		for (int round = 0; round < ROUNDS; round++) {
			String name = "이름 " + round;
			Color color = round % 2 == 0 ? Color.BLUE : Color.GREEN;

			assertThat(runTogether(List.of(
					() -> succeeds(() -> rename(collectionId, name)),
					() -> succeeds(() -> changeColor(collectionId, color))))).containsOnly(true);

			assertThat(collectionService.getDetail(me.getId(), collectionId))
					.extracting(CollectionDetailResponse::name, CollectionDetailResponse::color)
					.containsExactly(name, color);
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

	/** 성공하면 true, 이름 중복이면 false. 다른 예외는 그대로 던져 테스트가 실패하게 한다. */
	private static boolean succeeds(Runnable action) {
		try {
			action.run();
			return true;
		} catch (BusinessException exception) {
			assertThat(exception.getErrorCode()).isEqualTo(CollectionErrorCode.DUPLICATE_COLLECTION_NAME);
			return false;
		}
	}

	private Long create(String name) {
		return collectionService.create(me.getId(), new CollectionCreateRequest(name, null)).collectionId();
	}

	private void rename(Long collectionId, String name) {
		collectionService.update(me.getId(), collectionId, new CollectionUpdateRequest(name, null));
	}

	private void changeColor(Long collectionId, Color color) {
		collectionService.update(me.getId(), collectionId, new CollectionUpdateRequest(null, color));
	}
}
