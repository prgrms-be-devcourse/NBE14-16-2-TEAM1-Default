package com.linkproject.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 회원 탈퇴 요청 (USER-04, POST /api/members/me/withdrawal).
 *
 * <p>비밀번호는 이메일 회원에게만 필요하므로, 비었는지는 회원을 조회한 서비스에서 확인한다.
 */
public record WithdrawalRequest(
	@Schema(description = "비밀번호. 이메일 회원은 필수이고 소셜 회원은 보내지 않는다", example = "Passw0rd!")
	String password
) {
}
