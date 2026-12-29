package com.linkproject.member.dto;

import com.linkproject.auth.dto.SignupRequest;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * 비밀번호 변경 요청 (USER-03, PUT /api/members/me/password).
 *
 * <p>현재 비밀번호는 비었는지만 검사한다. 형식이 규칙과 달라도 틀린 비밀번호와 똑같이 WRONG_PASSWORD로 응답한다.
 */
public record PasswordChangeRequest(
	@Schema(description = "현재 비밀번호", example = "Passw0rd!")
	@NotBlank(message = "현재 비밀번호를 입력해 주세요.")
	String currentPassword,

	@Schema(description = "새 비밀번호 (8~20자, 영문·숫자·특수문자 각 1개 이상)", example = "NewPassw0rd!")
	@NotNull(message = "새 비밀번호를 입력해 주세요.")
	@Pattern(regexp = SignupRequest.PASSWORD_PATTERN,
		message = "비밀번호는 8~20자이며 영문·숫자·특수문자를 각각 1개 이상 포함해야 합니다.")
	String newPassword
) {
}
