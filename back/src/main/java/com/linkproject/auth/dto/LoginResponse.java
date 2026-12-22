package com.linkproject.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** 로그인 응답. Refresh Token은 본문이 아니라 쿠키로 보낸다. */
public record LoginResponse(
	@Schema(description = "Access Token (30분). 이후 요청의 Authorization 헤더에 \"Bearer {토큰}\"으로 넣는다",
		example = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.signature")
	String accessToken
) {
}
