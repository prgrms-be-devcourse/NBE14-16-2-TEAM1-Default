package com.linkproject.member.controller;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.linkproject.auth.controller.RefreshTokenCookie;
import com.linkproject.global.response.ApiResponse;
import com.linkproject.global.security.AuthMember;
import com.linkproject.global.security.LoginMember;
import com.linkproject.member.dto.MemberResponse;
import com.linkproject.member.dto.MemberUpdateRequest;
import com.linkproject.member.dto.PasswordChangeRequest;
import com.linkproject.member.dto.WithdrawalRequest;
import com.linkproject.member.service.MemberService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** 내 정보 API. 로그인한 회원 자신의 정보만 다룬다. */
@Tag(name = "Member", description = "내 정보·이메일 알림 설정·비밀번호 변경·탈퇴")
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

	@Operation(summary = "내 정보 수정 (USER-02, USER-08)",
		description = "보낸 값만 바꾼다. 닉네임은 2~10자의 한글·영문·숫자이고 다른 회원과 같아도 된다. "
			+ "이메일 알림은 꺼도 앱 알림과 인증번호 메일은 그대로다. 비밀번호를 묻지 않는다.")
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

	@Operation(summary = "비밀번호 변경 (USER-03)",
		description = "현재 비밀번호를 확인한 뒤 바꾼다. 새 비밀번호 규칙은 회원가입과 같다. "
			+ "바꾸면 Refresh Token을 모두 지우고 쿠키를 만료시키므로 모든 기기에서 다시 로그인해야 한다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "변경 성공",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":200,\"message\":null,\"content\":null}")))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
		description = "현재 비밀번호가 틀림, 현재와 같은 비밀번호, 입력값 오류",
		content = @Content(mediaType = "application/json", examples = {
			@ExampleObject(name = "40010 현재 비밀번호가 틀림",
				value = "{\"code\":40010,\"message\":\"현재 비밀번호가 올바르지 않습니다.\",\"content\":null}"),
			@ExampleObject(name = "40011 현재와 같은 비밀번호", value = "{\"code\":40011,"
				+ "\"message\":\"현재 비밀번호와 다른 비밀번호를 입력해 주세요.\",\"content\":null}")}))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
		description = "소셜 로그인 회원, 탈퇴 유예 중이거나 정지된 회원",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "40310 소셜 로그인 회원",
			value = "{\"code\":40310,\"message\":\"소셜 로그인 회원은 사용할 수 없습니다.\",\"content\":null}")))
	@PutMapping("/password")
	public ResponseEntity<ApiResponse<Void>> changePassword(@LoginMember AuthMember member,
		@Valid @RequestBody PasswordChangeRequest request) {
		memberService.changePassword(member.memberId(), request.currentPassword(), request.newPassword());
		return loggedOutResponse();
	}

	@Operation(summary = "회원 탈퇴 (USER-04)",
		description = "30일 동안 유예하고 그 안에는 되살릴 수 있다. 이메일 회원은 비밀번호를 보내야 하고, 소셜 회원은 본문 없이 불러도 된다. "
			+ "Refresh Token을 모두 지우고 쿠키를 만료시키며, 이미 발급한 Access Token으로 부른 요청도 바로 40316으로 막는다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "탈퇴 성공",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":200,\"message\":null,\"content\":null}")))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
		description = "비밀번호가 틀리거나 비어 있음, 관리자",
		content = @Content(mediaType = "application/json", examples = {
			@ExampleObject(name = "40010 비밀번호가 틀림",
				value = "{\"code\":40010,\"message\":\"현재 비밀번호가 올바르지 않습니다.\",\"content\":null}"),
			@ExampleObject(name = "40013 관리자",
				value = "{\"code\":40013,\"message\":\"관리자는 탈퇴할 수 없습니다.\",\"content\":null}")}))
	@PostMapping("/withdrawal")
	public ResponseEntity<ApiResponse<Void>> withdraw(@LoginMember AuthMember member,
		@RequestBody(required = false) WithdrawalRequest request) {
		memberService.withdraw(member.memberId(), request == null ? null : request.password());
		return loggedOutResponse();
	}

	/** 모든 기기에서 로그아웃시킨 뒤의 응답. 이 브라우저의 쿠키도 지운다. */
	private static ResponseEntity<ApiResponse<Void>> loggedOutResponse() {
		return ResponseEntity.ok()
			.header(HttpHeaders.SET_COOKIE, RefreshTokenCookie.expire().toString())
			.body(ApiResponse.ok());
	}
}
