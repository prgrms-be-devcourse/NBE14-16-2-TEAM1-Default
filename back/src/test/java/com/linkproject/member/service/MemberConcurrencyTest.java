package com.linkproject.member.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;

import com.linkproject.auth.exception.AuthErrorCode;
import com.linkproject.auth.repository.RefreshTokenRepository;
import com.linkproject.auth.service.AuthService;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.global.error.ErrorCode;
import com.linkproject.member.exception.MemberErrorCode;
import com.linkproject.member.repository.MemberRepository;

/** 비밀번호 변경과 탈퇴가 다른 요청과 겹쳐도 안전한지 실제 커밋으로 확인한다. 테스트마다 테이블을 비운다. */
@SpringBootTest
class MemberConcurrencyTest {

	private static final String EMAIL = "user@example.com";
	private static final String PASSWORD = "Passw0rd!";

	@Autowired
	private MemberService memberService;

	@Autowired
	private AuthService authService;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private TransactionTemplate transactionTemplate;

	private Long memberId;

	@BeforeEach
	void setUp() {
		memberId = memberService.signup(EMAIL, PASSWORD, "링크왕");
	}

	@AfterEach
	void tearDown() {
		refreshTokenRepository.deleteAllInBatch();
		collectionRepository.deleteAllInBatch();
		memberRepository.deleteAllInBatch();
	}

	@Test
	void 바꾸는_중에_다른_기기가_재발급해도_새_토큰이_남지_않는다() throws Exception {
		String token = authService.login(EMAIL, PASSWORD).refreshToken();

		ErrorCode result;
		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			Future<ErrorCode> refresh = transactionTemplate.execute(status -> {
				memberService.changePassword(memberId, PASSWORD, "NewPassw0rd!");
				Future<ErrorCode> future = executor.submit(() -> errorOf(() -> authService.refresh(token)));
				sleep(); // 재발급이 커밋을 기다리는 지점까지 가게 한다
				return future;
			});
			result = refresh.get();
		}

		assertThat(result).isEqualTo(AuthErrorCode.INVALID_REFRESH_TOKEN);
		assertThat(refreshTokenRepository.count()).isZero();
	}

	@Test
	void 같은_현재_비밀번호로_동시에_두_번_바꾸면_하나만_성공한다() throws Exception {
		CyclicBarrier barrier = new CyclicBarrier(2);
		List<ErrorCode> results = new ArrayList<>();
		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			for (Future<ErrorCode> future : executor.invokeAll(List.of(
				change(barrier, "FirstPass1!"), change(barrier, "SecondPass1!")))) {
				results.add(future.get());
			}
		}

		assertThat(results).containsExactlyInAnyOrder(null, MemberErrorCode.WRONG_PASSWORD);
	}

	@Test
	void 동시에_두_번_탈퇴하면_하나만_성공해_탈퇴_시각이_바뀌지_않는다() throws Exception {
		CyclicBarrier barrier = new CyclicBarrier(2);
		Callable<ErrorCode> request = () -> {
			barrier.await();
			return errorOf(() -> memberService.withdraw(memberId, PASSWORD));
		};
		List<ErrorCode> results = new ArrayList<>();
		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			for (Future<ErrorCode> future : executor.invokeAll(List.of(request, request))) {
				results.add(future.get());
			}
		}

		assertThat(results).containsExactlyInAnyOrder(null, AuthErrorCode.WITHDRAWAL_PENDING);
	}

	private Callable<ErrorCode> change(CyclicBarrier barrier, String newPassword) {
		return () -> {
			barrier.await();
			return errorOf(() -> memberService.changePassword(memberId, PASSWORD, newPassword));
		};
	}

	private static ErrorCode errorOf(Runnable action) {
		try {
			action.run();
			return null;
		} catch (BusinessException exception) {
			return exception.getErrorCode();
		}
	}

	private static void sleep() {
		try {
			Thread.sleep(300);
		} catch (InterruptedException exception) {
			throw new IllegalStateException(exception);
		}
	}
}
