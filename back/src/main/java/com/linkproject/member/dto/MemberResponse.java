package com.linkproject.member.dto;

import java.time.LocalDateTime;

import com.linkproject.member.entity.Member;
import com.linkproject.member.entity.Role;

import io.swagger.v3.oas.annotations.media.Schema;

/** 내 정보 (USER-01). 조회와 수정의 응답에 쓴다. */
public record MemberResponse(
	@Schema(example = "1")
	Long memberId,

	@Schema(example = "user@example.com")
	String email,

	@Schema(example = "토마토")
	String nickname,

	@Schema(description = "프로필 이미지 주소. null이면 기본 이미지를 보여 준다", nullable = true)
	String profileImage,

	@Schema(example = "USER")
	Role role,

	@Schema(description = "이메일 알림 수신 여부", example = "true")
	boolean emailNotificationEnabled,

	@Schema(name = "isSocial", description = "소셜 로그인 회원인지. true면 비밀번호 변경 메뉴를 숨긴다", example = "false")
	boolean isSocial,

	@Schema(description = "가입한 시각", example = "2026-12-24T09:00:00+09:00")
	LocalDateTime createdAt
) {

	public static MemberResponse from(Member member, boolean isSocial) {
		return new MemberResponse(
			member.getId(),
			member.getEmail(),
			member.getNickname(),
			member.getProfileImage(),
			member.getRole(),
			member.isEmailNotificationEnabled(),
			isSocial,
			member.getCreatedAt()
		);
	}
}
