package com.linkproject.auth.controller;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.linkproject.auth.dto.LoginRequest;
import com.linkproject.auth.dto.LoginResponse;
import com.linkproject.auth.dto.SignupRequest;
import com.linkproject.auth.dto.SignupResponse;
import com.linkproject.auth.service.AuthService;
import com.linkproject.auth.service.IssuedTokens;
import com.linkproject.global.response.ApiResponse;
import com.linkproject.member.service.MemberService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Tag(name = "Auth", description = "회원가입·로그인·토큰 재발급·로그아웃")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/auth")
public class AuthController {

	private final MemberService memberService;
	private final AuthService authService;

	@Operation(summary = "회원가입 (AUTH-01)",
		description = "가입과 함께 기본 서랍 \"미분류\"를 만든다. 자동 로그인은 하지 않는다. 이메일은 소문자로 저장한다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "가입 성공",
		useReturnTypeSchema = true,
		content = @Content(examples = @ExampleObject(
			value = "{\"code\":200,\"message\":null,\"content\":{\"memberId\":1}}")))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "입력값 오류",
		content = @Content(examples = @ExampleObject(value = "{\"code\":40000,\"message\":\"입력값이 올바르지 않습니다.\","
			+ "\"content\":{\"fieldErrors\":[{\"field\":\"password\","
			+ "\"reason\":\"비밀번호는 8~20자이며 영문·숫자·특수문자를 각각 1개 이상 포함해야 합니다.\"}]}}")))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "이미 가입된 이메일",
		content = @Content(examples = @ExampleObject(
			value = "{\"code\":40910,\"message\":\"이미 가입된 이메일입니다.\",\"content\":null}")))
	@PostMapping("/signup")
	public ResponseEntity<ApiResponse<SignupResponse>> signup(@Valid @RequestBody SignupRequest request) {
		Long memberId = memberService.signup(request.email(), request.password(), request.nickname());
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(new SignupResponse(memberId)));
	}

	@Operation(summary = "로그인 (AUTH-02)",
		description = "Access Token(30분)은 본문, Refresh Token(7일)은 HttpOnly 쿠키로 발급한다. "
			+ "이메일과 비밀번호 중 무엇이 틀렸는지는 알려 주지 않는다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "로그인 성공",
		useReturnTypeSchema = true,
		content = @Content(examples = @ExampleObject(value = "{\"code\":200,\"message\":null,"
			+ "\"content\":{\"accessToken\":\"eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.signature\"}}")))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "이메일이나 비밀번호가 비어 있음",
		content = @Content(examples = @ExampleObject(value = "{\"code\":40000,\"message\":\"입력값이 올바르지 않습니다.\","
			+ "\"content\":{\"fieldErrors\":[{\"field\":\"password\",\"reason\":\"비밀번호를 입력해 주세요.\"}]}}")))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "이메일 또는 비밀번호가 틀림",
		content = @Content(examples = @ExampleObject(
			value = "{\"code\":40115,\"message\":\"이메일 또는 비밀번호가 올바르지 않습니다.\",\"content\":null}")))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "정지된 회원",
		content = @Content(examples = @ExampleObject(
			value = "{\"code\":40315,\"message\":\"정지된 회원입니다.\",\"content\":null}")))
	@PostMapping("/login")
	public ResponseEntity<ApiResponse<LoginResponse>> login(@Valid @RequestBody LoginRequest request) {
		return tokenResponse(authService.login(request.email(), request.password()));
	}

	private static ResponseEntity<ApiResponse<LoginResponse>> tokenResponse(IssuedTokens tokens) {
		return ResponseEntity.ok()
			.header(HttpHeaders.SET_COOKIE, RefreshTokenCookie.create(tokens.refreshToken()).toString())
			.body(ApiResponse.ok(new LoginResponse(tokens.accessToken())));
	}
}
