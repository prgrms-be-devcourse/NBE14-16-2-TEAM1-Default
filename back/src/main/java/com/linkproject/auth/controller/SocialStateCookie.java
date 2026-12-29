package com.linkproject.auth.controller;

import java.time.Duration;

import org.springframework.http.ResponseCookie;

/**
 * 소셜 로그인의 state 쿠키. 로그인을 시작한 브라우저와 콜백을 받은 브라우저가 같은지 확인한다.
 *
 * <p>소셜 서비스에서 돌아올 때도 쿠키가 와야 하므로 SameSite가 Strict가 아니라 Lax다 (API 명세 1-4).
 */
final class SocialStateCookie {

	static final String NAME = "oauthState";
	private static final Duration VALIDITY = Duration.ofMinutes(10);

	private SocialStateCookie() {
	}

	static ResponseCookie create(String state) {
		return build(state, VALIDITY);
	}

	static ResponseCookie expire() {
		return build("", Duration.ZERO);
	}

	private static ResponseCookie build(String value, Duration maxAge) {
		return ResponseCookie.from(NAME, value)
			.httpOnly(true)
			.secure(true)
			.sameSite("Lax")
			.path("/api/auth")
			.maxAge(maxAge)
			.build();
	}
}
