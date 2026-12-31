package com.linkproject.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record EmailUnsubscribeRequest(
	@Schema(description = "메일의 수신 거부 링크에 있는 token 값. 메일을 보낸 뒤 30일 동안 쓸 수 있다",
		example = "eyJhbGciOiJIUzI1NiJ9.eyJwdXJwb3NlIjoiVU5TVUJTQ1JJQkUifQ.signature")
	String token
) {
}
