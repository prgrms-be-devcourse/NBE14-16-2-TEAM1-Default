package com.linkproject.member.dto;

import com.linkproject.auth.dto.SignupRequest;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;

/**
 * 내 정보 수정 요청 (USER-02, USER-08, PATCH /api/members/me). 보낸 값만 바꾸고, 보내지 않은(null) 값은 그대로 둔다.
 */
public record MemberUpdateRequest(
	@Schema(description = "닉네임 (2~10자, 한글·영문·숫자). 규칙은 회원가입과 같다", example = "방울토마토")
	@Pattern(regexp = SignupRequest.NICKNAME_PATTERN, message = "닉네임은 2~10자의 한글·영문·숫자만 사용할 수 있습니다.")
	String nickname,
	@Schema(description = "이메일 알림 수신 여부. 꺼도 앱 알림과 인증번호 메일은 그대로다", example = "false")
	Boolean emailNotificationEnabled
) {
}
