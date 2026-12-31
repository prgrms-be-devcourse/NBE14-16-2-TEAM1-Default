package com.linkproject.member.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.linkproject.global.response.ApiResponse;
import com.linkproject.member.dto.EmailUnsubscribeRequest;
import com.linkproject.member.service.MemberService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@Tag(name = "Member")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/email-unsubscribe")
public class EmailUnsubscribeController {

	private final MemberService memberService;

	@Operation(summary = "이메일 수신 거부 (USER-08)",
		description = "메일의 수신 거부 링크로 연 화면에서 부른다. 로그인하지 않아도 되고, 이미 꺼져 있어도 성공이다. "
			+ "다시 켜려면 내 정보 수정을 쓴다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "수신 거부 성공",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":200,\"message\":null,\"content\":null}")))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
		description = "토큰이 없음·만료·위조됐거나, 토큰의 회원이 없음",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "40018 쓸 수 없는 토큰",
			value = "{\"code\":40018,\"message\":\"만료되었거나 올바르지 않은 토큰입니다.\",\"content\":null}")))
	@PostMapping
	public ResponseEntity<ApiResponse<Void>> unsubscribe(@RequestBody EmailUnsubscribeRequest request) {
		memberService.unsubscribeEmail(request.token());
		return ResponseEntity.ok(ApiResponse.ok());
	}
}
