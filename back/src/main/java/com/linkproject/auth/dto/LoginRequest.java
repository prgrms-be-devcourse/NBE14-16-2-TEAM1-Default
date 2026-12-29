package com.linkproject.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/**
 * 로그인 요청 (AUTH-02, POST /api/auth/login). 탈퇴 복구(USER-07, POST /api/auth/restore)도 같은 값을 받는다.
 *
 * <p>비었는지만 검사한다. 형식이 가입 규칙과 달라도 틀린 이메일·비밀번호와 똑같이 INVALID_CREDENTIALS로 응답한다.
 */
public record LoginRequest(
	@Schema(description = "이메일", example = "user@example.com")
	@NotBlank(message = "이메일을 입력해 주세요.")
	String email,

	@Schema(description = "비밀번호", example = "Password1!")
	@NotBlank(message = "비밀번호를 입력해 주세요.")
	String password
) {
}
