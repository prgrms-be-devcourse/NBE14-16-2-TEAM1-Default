package com.linkproject.auth.controller;

import org.springframework.http.ResponseCookie;

import com.linkproject.auth.entity.RefreshToken;

/** Refresh Token 쿠키. 속성은 기능 명세 P0-3 토큰 정책을 따른다. */
final class RefreshTokenCookie {

	static final String NAME = "refreshToken";
	/** 재발급과 로그아웃에만 보내면 되므로 다른 API 요청에는 쿠키가 실리지 않게 한다. */
	private static final String PATH = "/api/auth";

	private RefreshTokenCookie() {
	}

	static ResponseCookie create(String refreshToken) {
		return ResponseCookie.from(NAME, refreshToken)
			.httpOnly(true)
			.secure(true)
			.sameSite("Strict")
			.path(PATH)
			.maxAge(RefreshToken.VALIDITY)
			.build();
	}
}
