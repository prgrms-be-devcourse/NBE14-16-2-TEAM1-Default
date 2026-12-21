package com.linkproject.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** 회원가입 응답. 자동 로그인은 하지 않으므로 회원 ID만 돌려준다. */
public record SignupResponse(
	@Schema(description = "가입한 회원 ID", example = "1")
	Long memberId
) {
}
