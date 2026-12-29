package com.linkproject.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.time.LocalDateTime;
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
import org.springframework.test.util.ReflectionTestUtils;

import com.linkproject.auth.exception.AuthErrorCode;
import com.linkproject.auth.repository.RefreshTokenRepository;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.global.error.ErrorCode;
import com.linkproject.member.entity.Member;
import com.linkproject.member.entity.MemberStatus;
import com.linkproject.member.exception.MemberErrorCode;
import com.linkproject.member.repository.MemberRepository;
import com.linkproject.member.service.MemberService;

/** 탈퇴 복구. 에러로 응답해도 복구가 저장되는지 실제 커밋으로 확인하려고 테스트마다 테이블을 비운다. */
@SpringBootTest
class AuthRestoreTest {

	private static final String EMAIL = "user@example.com";
	private static final String PASSWORD = "Password1!";

	@Autowired
	private AuthService authService;

	@Autowired
	private MemberService memberService;

	@Autowired
	private RefreshTokenService refreshTokenService;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private MemberRepository memberRepository;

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
	void 복구하면_로그인한_것과_같고_다시_쓸_수_있다() {
		memberService.withdraw(memberId, PASSWORD);

		IssuedTokens tokens = authService.restore(" USER@example.com ", PASSWORD);

		Member restored = find();
		assertThat(restored.isWithdrawn()).isFalse();
		assertThat(restored.getLastLoginAt()).isNotNull().isEqualTo(restored.getLastAccessAt());
		assertThat(tokens.accessToken()).isNotBlank();
		assertThatCode(() -> authService.refresh(tokens.refreshToken())).doesNotThrowAnyException();
		assertThatCode(() -> authService.login(EMAIL, PASSWORD)).doesNotThrowAnyException();
	}

	@Test
	void 탈퇴와_동시에_로그인해_남은_토큰은_복구할_때_지운다() {
		memberService.withdraw(memberId, PASSWORD);
		String left = refreshTokenService.issue(find());

		authService.restore(EMAIL, PASSWORD);

		assertThat(errorOf(() -> authService.refresh(left))).isEqualTo(AuthErrorCode.INVALID_REFRESH_TOKEN);
		assertThat(refreshTokenRepository.count()).isEqualTo(1);
	}

	@Test
	void 정지된_회원은_복구를_저장하고_토큰_없이_USER_SUSPENDED다() {
		memberService.withdraw(memberId, PASSWORD);
		change("status", MemberStatus.SUSPENDED);

		assertThat(restore(EMAIL, PASSWORD)).isEqualTo(AuthErrorCode.USER_SUSPENDED);

		Member restored = find();
		assertThat(restored.isWithdrawn()).isFalse();
		assertThat(restored.isSuspended()).isTrue();
		assertThat(restored.getLastLoginAt()).isNull();
		assertThat(refreshTokenRepository.count()).isZero();
	}

	@Test
	void 이메일이나_비밀번호가_틀리면_INVALID_CREDENTIALS고_복구하지_않는다() {
		memberService.withdraw(memberId, PASSWORD);

		assertThat(restore(EMAIL, "Wrong1234!")).isEqualTo(AuthErrorCode.INVALID_CREDENTIALS);
		assertThat(restore("none@example.com", PASSWORD)).isEqualTo(AuthErrorCode.INVALID_CREDENTIALS);

		assertThat(find().isWithdrawn()).isTrue();
	}

	@Test
	void 비밀번호가_없는_소셜_회원은_INVALID_CREDENTIALS다() {
		memberService.withdraw(memberId, PASSWORD);
		change("password", null);

		assertThat(restore(EMAIL, PASSWORD)).isEqualTo(AuthErrorCode.INVALID_CREDENTIALS);
	}

	@Test
	void 탈퇴하지_않았으면_RESTORE_NOT_AVAILABLE이고_로그인은_유지된다() {
		String token = authService.login(EMAIL, PASSWORD).refreshToken();

		assertThat(restore(EMAIL, PASSWORD)).isEqualTo(MemberErrorCode.RESTORE_NOT_AVAILABLE);

		assertThatCode(() -> authService.refresh(token)).doesNotThrowAnyException();
	}

	@Test
	void 탈퇴한_지_30일_전까지만_복구할_수_있다() {
		change("withdrawnAt", LocalDateTime.now().minusDays(30));
		assertThat(restore(EMAIL, PASSWORD)).isEqualTo(MemberErrorCode.RESTORE_NOT_AVAILABLE);
		assertThat(find().isWithdrawn()).isTrue();

		change("withdrawnAt", LocalDateTime.now().minusDays(30).plusMinutes(1));
		assertThat(restore(EMAIL, PASSWORD)).isNull();
	}

	@Test
	void 동시에_두_번_복구하면_하나만_성공해_로그인이_끊기지_않는다() throws Exception {
		memberService.withdraw(memberId, PASSWORD);
		CyclicBarrier barrier = new CyclicBarrier(2);
		Callable<ErrorCode> request = () -> {
			barrier.await();
			return restore(EMAIL, PASSWORD);
		};

		List<ErrorCode> results = new ArrayList<>();
		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			for (Future<ErrorCode> future : executor.invokeAll(List.of(request, request))) {
				results.add(future.get());
			}
		}

		assertThat(results).containsExactlyInAnyOrder(null, MemberErrorCode.RESTORE_NOT_AVAILABLE);
		assertThat(refreshTokenRepository.count()).isEqualTo(1);
	}

	private Member find() {
		return memberRepository.findById(memberId).orElseThrow();
	}

	private void change(String field, Object value) {
		Member member = find();
		ReflectionTestUtils.setField(member, field, value);
		memberRepository.save(member);
	}

	private ErrorCode restore(String email, String password) {
		return errorOf(() -> authService.restore(email, password));
	}

	private static ErrorCode errorOf(Runnable action) {
		try {
			action.run();
			return null;
		} catch (BusinessException exception) {
			return exception.getErrorCode();
		}
	}
}
