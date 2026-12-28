package com.linkproject.member.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.linkproject.global.response.ApiResponse;
import com.linkproject.global.security.AuthMember;
import com.linkproject.global.security.LoginMember;
import com.linkproject.member.dto.MemberResponse;
import com.linkproject.member.dto.MemberUpdateRequest;
import com.linkproject.member.service.MemberService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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

	@Operation(summary = "닉네임 수정 (USER-02)",
		description = "보낸 값만 바꾼다. 닉네임은 2~10자의 한글·영문·숫자이고 다른 회원과 같아도 된다. 비밀번호를 묻지 않는다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "수정 성공",
		useReturnTypeSchema = true)
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "닉네임 규칙에 맞지 않음",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
			{"code":40000,"message":"입력값이 올바르지 않습니다.",\
			"content":{"fieldErrors":[{"field":"nickname",\
			"reason":"닉네임은 2~10자의 한글·영문·숫자만 사용할 수 있습니다."}]}}""")))
	@PatchMapping
	public ResponseEntity<ApiResponse<MemberResponse>> updateMe(@LoginMember AuthMember member,
		@Valid @RequestBody MemberUpdateRequest request) {
		return ResponseEntity.ok(ApiResponse.ok(memberService.updateMe(member.memberId(), request)));
	}
}
