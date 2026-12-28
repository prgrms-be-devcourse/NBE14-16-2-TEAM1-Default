package com.linkproject.auth.service;

import java.time.LocalDateTime;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.auth.exception.AuthErrorCode;
import com.linkproject.auth.jwt.JwtTokenProvider;
import com.linkproject.auth.policy.MemberStatusPolicy;
import com.linkproject.global.error.BusinessException;
import com.linkproject.member.entity.Member;
import com.linkproject.member.service.MemberService;

/**
 * 인증 서비스: 로그인, 토큰 재발급.
 */
@Service
@Transactional(readOnly = true)
public class AuthService {

	private final MemberService memberService;
	private final PasswordEncoder passwordEncoder;
	private final JwtTokenProvider jwtTokenProvider;
	private final RefreshTokenService refreshTokenService;
	/** 없는 이메일이거나 비밀번호가 없는 소셜 회원일 때 비교할 해시. 응답 시간으로 가입 여부를 알아낼 수 없게 한다. */
	private final String dummyPassword;

	public AuthService(MemberService memberService, PasswordEncoder passwordEncoder,
		JwtTokenProvider jwtTokenProvider, RefreshTokenService refreshTokenService) {
		this.memberService = memberService;
		this.passwordEncoder = passwordEncoder;
		this.jwtTokenProvider = jwtTokenProvider;
		this.refreshTokenService = refreshTokenService;
		this.dummyPassword = passwordEncoder.encode("dummy-password");
	}

	/**
	 * 로그인 (AUTH-02). 이메일과 비밀번호가 맞으면 마지막 로그인 시각을 기록하고 Access·Refresh Token을 발급한다.
	 * 다른 기기의 로그인은 유지한다.
	 *
	 * <ul>
	 *   <li>이메일과 비밀번호 중 무엇이 틀렸는지 구분하지 않고 INVALID_CREDENTIALS로 응답한다.
	 *       비밀번호가 없는 소셜 회원도 같다</li>
	 *   <li>탈퇴한 지 30일이 지난 회원은 되살릴 수 없으므로 없는 회원처럼 응답한다</li>
	 *   <li>탈퇴 유예(WITHDRAWAL_PENDING)와 정지(USER_SUSPENDED)는 비밀번호가 맞을 때만 알려 준다</li>
	 * </ul>
	 */
	@Transactional
	public IssuedTokens login(String email, String rawPassword) {
		LocalDateTime now = LocalDateTime.now();
		Member member = memberService.findByEmail(email).orElse(null);
		boolean hasPassword = member != null && member.getPassword() != null;
		boolean matches = passwordEncoder.matches(rawPassword, hasPassword ? member.getPassword() : dummyPassword);
		if (!hasPassword || !matches || member.isWithdrawalGraceOver(now)) {
			throw new BusinessException(AuthErrorCode.INVALID_CREDENTIALS);
		}
		MemberStatusPolicy.checkUsable(member);

		member.updateLastLoginAt(now);
		return issueTokens(member, refreshTokenService.issue(member));
	}

	/**
	 * 토큰 재발급 (AUTH-03). Refresh Token을 새것으로 바꾸고 Access Token도 새로 발급한다.
	 *
	 * <p>재발급하는 동안은 다시 로그인할 일이 없으므로 마지막 로그인 시각도 갱신한다. 그러지 않으면 매일 쓰는 회원도
	 * 브리핑 대상(최근 7일 로그인)에서 빠진다.
	 *
	 * <p>재사용을 감지해 지운 토큰이 롤백되지 않게, 여기서도 BusinessException에는 롤백하지 않는다.
	 */
	@Transactional(noRollbackFor = BusinessException.class)
	public IssuedTokens refresh(String refreshToken) {
		RefreshTokenService.RotatedToken rotated = refreshTokenService.rotate(refreshToken);
		Member member = rotated.member();
		member.updateLastLoginAt(LocalDateTime.now());
		return issueTokens(member, rotated.token());
	}

	private IssuedTokens issueTokens(Member member, String refreshToken) {
		return new IssuedTokens(jwtTokenProvider.createAccessToken(member.getId(), member.getRole()), refreshToken);
	}
}
