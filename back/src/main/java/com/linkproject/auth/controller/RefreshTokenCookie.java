package com.linkproject.auth.controller;

import java.time.Duration;

import org.springframework.http.ResponseCookie;

import com.linkproject.auth.entity.RefreshToken;

/** Refresh Token 쿠키. 속성은 기능 명세 P0-3 토큰 정책을 따른다. */
public final class RefreshTokenCookie {

	static final String NAME = "refreshToken";
	/** 재발급과 로그아웃에만 보내면 되므로 다른 API 요청에는 쿠키가 실리지 않게 한다. */
	private static final String PATH = "/api/auth";

	private RefreshTokenCookie() {
	}

	static ResponseCookie create(String refreshToken) {
		return build(refreshToken, RefreshToken.VALIDITY);
	}

	/** 브라우저에 저장된 쿠키를 지운다. 이름과 경로가 발급할 때와 같아야 지워진다. */
	public static ResponseCookie expire() {
		return build("", Duration.ZERO);
	}

	private static ResponseCookie build(String value, Duration maxAge) {
		return ResponseCookie.from(NAME, value)
			.httpOnly(true)
			.secure(true)
			.sameSite("Strict")
			.path(PATH)
			.maxAge(maxAge)
			.build();
	}
}
