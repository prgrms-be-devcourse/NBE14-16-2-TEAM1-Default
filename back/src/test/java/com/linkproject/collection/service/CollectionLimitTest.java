package com.linkproject.collection.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.linkproject.collection.dto.CollectionCreateRequest;
import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.exception.CollectionErrorCode;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

/**
 * 이슈 #94 완료 조건: 미분류를 포함해 100개까지, 101번째는 40921. 동시에 만들어도 넘지 않는다.
 * 여러 스레드가 커밋된 데이터를 봐야 해서 테스트 트랜잭션 없이 돌리고 끝나면 지운다.
 */
@SpringBootTest
class CollectionLimitTest {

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
	void 미분류를_포함해_100개까지_만들고_101번째는_40921이다() {
		fillUpTo(Collection.MAX_PER_MEMBER - 1);

		create("100번째");

		assertThat(collectionRepository.countByMemberId(me.getId())).isEqualTo(100);
		assertThatThrownBy(() -> create("101번째"))
				.isInstanceOfSatisfying(BusinessException.class, exception -> {
					assertThat(exception.getErrorCode()).isEqualTo(CollectionErrorCode.COLLECTION_LIMIT_EXCEEDED);
					assertThat(exception.getErrorCode().getCode()).isEqualTo(40921);
				});
	}

	@Test
	void 다른_회원의_서랍은_세지_않는다() {
		fillUpTo(Collection.MAX_PER_MEMBER);
		Member other = memberRepository.save(Member.create("other@test.com", "{bcrypt}hash", "다른"));
		collectionService.createDefaultCollection(other);

		assertThat(collectionService.create(other.getId(), new CollectionCreateRequest("개발 공부", null)).collectionId())
				.isNotNull();
	}

	@Test
	void 한_자리_남았을_때_동시에_만들면_하나만_성공한다() throws Exception {
		fillUpTo(Collection.MAX_PER_MEMBER - 1);
		int requests = 4;
		CountDownLatch start = new CountDownLatch(1);
		List<Future<Boolean>> results = new ArrayList<>();

		try (ExecutorService executor = Executors.newFixedThreadPool(requests)) {
			for (int i = 0; i < requests; i++) {
				String name = "동시 " + i;
				results.add(executor.submit(() -> {
					start.await();
					return createOrLimitExceeded(name);
				}));
			}
			start.countDown();
		}

		int succeeded = 0;
		for (Future<Boolean> result : results) {
			succeeded += result.get() ? 1 : 0;
		}
		assertThat(succeeded).isEqualTo(1);
		assertThat(collectionRepository.countByMemberId(me.getId())).isEqualTo(100);
	}

	/** 만들었으면 true, 개수 제한에 걸렸으면 false. 다른 예외는 그대로 던져 테스트가 실패하게 한다. */
	private boolean createOrLimitExceeded(String name) {
		try {
			create(name);
			return true;
		} catch (BusinessException exception) {
			assertThat(exception.getErrorCode()).isEqualTo(CollectionErrorCode.COLLECTION_LIMIT_EXCEEDED);
			return false;
		}
	}

	private void create(String name) {
		collectionService.create(me.getId(), new CollectionCreateRequest(name, null));
	}

	/** 미분류를 포함해 서랍이 total개가 되도록 채운다. */
	private void fillUpTo(int total) {
		collectionRepository.saveAll(IntStream.range(1, total)
				.mapToObj(number -> Collection.create(me, "서랍 " + number))
				.toList());
	}
}
