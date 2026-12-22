package com.linkproject.auth.service;

import java.time.LocalDateTime;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.auth.exception.AuthErrorCode;
import com.linkproject.auth.jwt.JwtTokenProvider;
import com.linkproject.global.error.BusinessException;
import com.linkproject.member.entity.Member;
import com.linkproject.member.entity.MemberStatus;
import com.linkproject.member.service.MemberService;

/**
 * 인증 서비스: 로그인.
 */
@Service
@Transactional(readOnly = true)
public class AuthService {

	private final MemberService memberService;
	private final PasswordEncoder passwordEncoder;
	private final JwtTokenProvider jwtTokenProvider;
	private final RefreshTokenService refreshTokenService;
	/** 없는 이메일일 때 비교할 해시. 응답 시간으로 가입 여부를 알아낼 수 없게 한다. */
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
	 *   <li>이메일과 비밀번호 중 무엇이 틀렸는지 구분하지 않고 INVALID_CREDENTIALS로 응답한다 (D-11)</li>
	 *   <li>정지 여부는 비밀번호가 맞을 때만 알려 준다 (USER_SUSPENDED)</li>
	 * </ul>
	 */
	@Transactional
	public IssuedTokens login(String email, String rawPassword) {
		Member member = memberService.findByEmail(email).orElse(null);
		String encodedPassword = member == null ? dummyPassword : member.getPassword();
		boolean matches = passwordEncoder.matches(rawPassword, encodedPassword);
		if (member == null || !matches || member.getStatus() == MemberStatus.WITHDRAWN) {
			throw new BusinessException(AuthErrorCode.INVALID_CREDENTIALS);
		}
		if (!member.isActive()) {
			throw new BusinessException(AuthErrorCode.USER_SUSPENDED);
		}

		member.updateLastLoginAt(LocalDateTime.now());
		return new IssuedTokens(jwtTokenProvider.createAccessToken(member.getId(), member.getRole()),
			refreshTokenService.issue(member));
	}
}
