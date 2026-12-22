package com.linkproject.auth.service;

/** 로그인·재발급으로 발급한 토큰. Access Token은 응답 본문에, Refresh Token은 쿠키에 담는다. */
public record IssuedTokens(String accessToken, String refreshToken) {
}
