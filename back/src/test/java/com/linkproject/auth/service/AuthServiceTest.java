package com.linkproject.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.auth.exception.AuthErrorCode;
import com.linkproject.auth.jwt.JwtTokenProvider;
import com.linkproject.global.error.BusinessException;
import com.linkproject.global.error.ErrorCode;
import com.linkproject.member.entity.Member;
import com.linkproject.member.entity.MemberStatus;
import com.linkproject.member.repository.MemberRepository;
import com.linkproject.member.service.MemberService;

import jakarta.persistence.EntityManager;

@SpringBootTest
@Transactional
class AuthServiceTest {

	private static final String EMAIL = "user@example.com";
	private static final String PASSWORD = "Password1!";

	@Autowired
	private AuthService authService;

	@Autowired
	private MemberService memberService;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private JwtTokenProvider jwtTokenProvider;

	@Autowired
	private EntityManager entityManager;

	private Member member;

	@BeforeEach
	void setUp() {
		Long memberId = memberService.signup(EMAIL, PASSWORD, "링크왕");
		member = memberRepository.findById(memberId).orElseThrow();
	}

	@Test
	void 로그인하면_회원_ID가_든_토큰을_주고_마지막_로그인과_접속_시각을_기록한다() {
		assertThat(member.getLastLoginAt()).isNull();

		String token = authService.login(EMAIL, PASSWORD).accessToken();

		assertThat(jwtTokenProvider.getMemberId(token)).isEqualTo(member.getId());
		assertThat(member.getLastLoginAt()).isNotNull();
		assertThat(member.getLastAccessAt()).isEqualTo(member.getLastLoginAt());
	}

	/** 전각 공백(U+3000)은 @Email을 통과하므로 가입과 로그인이 같은 방식으로 지워야 한다 (PR #75 리뷰). */
	@ParameterizedTest
	@ValueSource(strings = {"USER@Example.com", "\u3000user@example.com", "user@example.com\u3000"})
	void 대소문자나_앞뒤_공백이_달라도_같은_회원으로_로그인한다(String email) {
		assertThat(jwtTokenProvider.getMemberId(authService.login(email, PASSWORD).accessToken()))
			.isEqualTo(member.getId());
	}

	@Test
	void 없는_이메일과_틀린_비밀번호는_같은_에러다() {
		assertLoginFails("none@example.com", PASSWORD, AuthErrorCode.INVALID_CREDENTIALS);
		assertLoginFails(EMAIL, "Wrong1234!", AuthErrorCode.INVALID_CREDENTIALS);
		assertThat(member.getLastLoginAt()).isNull();
	}

	@Test
	void 비밀번호는_대소문자를_구분하고_아주_길어도_INVALID_CREDENTIALS다() {
		assertLoginFails(EMAIL, "password1!", AuthErrorCode.INVALID_CREDENTIALS);
		assertLoginFails(EMAIL, PASSWORD + "a".repeat(200), AuthErrorCode.INVALID_CREDENTIALS);
	}

	/** 비밀번호가 없으면 가짜 해시와 비교하므로, 그 해시의 원문을 보내도 로그인되면 안 된다. */
	@ParameterizedTest
	@ValueSource(strings = {PASSWORD, "dummy-password"})
	void 비밀번호가_없는_소셜_회원은_INVALID_CREDENTIALS다(String password) {
		ReflectionTestUtils.setField(member, "password", null);

		assertLoginFails(EMAIL, password, AuthErrorCode.INVALID_CREDENTIALS);
	}

	@Test
	void 정지_회원은_비밀번호가_맞을_때만_USER_SUSPENDED다() {
		ReflectionTestUtils.setField(member, "status", MemberStatus.SUSPENDED);

		assertLoginFails(EMAIL, PASSWORD, AuthErrorCode.USER_SUSPENDED);
		assertLoginFails(EMAIL, "Wrong1234!", AuthErrorCode.INVALID_CREDENTIALS);
	}

	@Test
	void 탈퇴_유예_회원은_비밀번호가_맞을_때만_WITHDRAWAL_PENDING이다() {
		withdraw(LocalDateTime.now().minusDays(30).plusMinutes(1));

		assertLoginFails(EMAIL, PASSWORD, AuthErrorCode.WITHDRAWAL_PENDING);
		assertLoginFails(EMAIL, "Wrong1234!", AuthErrorCode.INVALID_CREDENTIALS);
		assertThat(member.getLastLoginAt()).isNull();
	}

	@Test
	void 탈퇴_유예와_정지에_둘_다_해당하면_WITHDRAWAL_PENDING이다() {
		withdraw(LocalDateTime.now());
		ReflectionTestUtils.setField(member, "status", MemberStatus.SUSPENDED);

		assertLoginFails(EMAIL, PASSWORD, AuthErrorCode.WITHDRAWAL_PENDING);
	}

	@Test
	void 탈퇴한_지_30일이_지나면_INVALID_CREDENTIALS다() {
		withdraw(LocalDateTime.now().minusDays(30));

		assertLoginFails(EMAIL, PASSWORD, AuthErrorCode.INVALID_CREDENTIALS);
	}

	@Test
	void 재발급하면_마지막_접속_시각만_바뀌고_마지막_로그인_시각은_그대로다() {
		String refreshToken = authService.login(EMAIL, PASSWORD).refreshToken();
		LocalDateTime yesterday = LocalDateTime.now().minusDays(1);
		member.recordLogin(yesterday);

		authService.refresh(refreshToken);

		assertThat(member.getLastLoginAt()).isEqualTo(yesterday);
		assertThat(member.getLastAccessAt()).isAfter(yesterday);
	}

	/** 회원을 읽어 둔 뒤 다른 요청이 회원 정보를 바꾸고 먼저 저장한 상황 (PR #85 리뷰). */
	@Test
	void 로그인과_재발급은_다른_요청이_바꾼_회원_정보를_덮어쓰지_않는다() {
		String refreshToken = authService.login(EMAIL, PASSWORD).refreshToken();
		entityManager.flush();
		entityManager.createNativeQuery("update member set status = 'SUSPENDED', nickname = '새닉네임' where id = :id")
			.setParameter("id", member.getId())
			.executeUpdate();

		authService.login(EMAIL, PASSWORD);
		entityManager.flush();
		assertChangedByOtherRequest();

		authService.refresh(refreshToken);
		entityManager.flush();
		assertChangedByOtherRequest();
	}

	private void withdraw(LocalDateTime withdrawnAt) {
		ReflectionTestUtils.setField(member, "withdrawnAt", withdrawnAt);
	}

	private void assertChangedByOtherRequest() {
		Object[] row = (Object[])entityManager.createNativeQuery("select status, nickname from member where id = :id")
			.setParameter("id", member.getId())
			.getSingleResult();
		assertThat(row).containsExactly("SUSPENDED", "새닉네임");
	}

	private void assertLoginFails(String email, String password, ErrorCode expected) {
		assertThatThrownBy(() -> authService.login(email, password))
			.isInstanceOf(BusinessException.class)
			.extracting(exception -> ((BusinessException)exception).getErrorCode())
			.isEqualTo(expected);
	}
}
