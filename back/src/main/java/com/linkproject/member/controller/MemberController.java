package com.linkproject.member.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.linkproject.global.response.ApiResponse;
import com.linkproject.global.security.AuthMember;
import com.linkproject.global.security.LoginMember;
import com.linkproject.member.dto.MemberResponse;
import com.linkproject.member.service.MemberService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/** 내 정보 API. 로그인한 회원 자신의 정보만 다룬다. */
@Tag(name = "Member", description = "내 정보·비밀번호 변경·탈퇴")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/members/me")
public class MemberController {

	private final MemberService memberService;

	@Operation(summary = "내 정보 조회 (USER-01)")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "조회 성공",
		useReturnTypeSchema = true)
	@GetMapping
	public ResponseEntity<ApiResponse<MemberResponse>> getMe(@LoginMember AuthMember member) {
		return ResponseEntity.ok(ApiResponse.ok(memberService.getMe(member.memberId())));
	}
}
