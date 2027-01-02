package com.linkproject.auth.controller;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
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
import io.swagger.v3.oas.annotations.Parameter;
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
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "이미 사용 중인 이메일",
		content = @Content(examples = @ExampleObject(
			value = "{\"code\":40910,\"message\":\"이미 사용 중인 이메일입니다.\",\"content\":null}")))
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
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "탈퇴 유예 중이거나 정지된 회원",
		content = @Content(examples = {
			@ExampleObject(name = "40316 탈퇴 유예",
				value = "{\"code\":40316,\"message\":\"탈퇴 유예 중인 회원입니다.\",\"content\":null}"),
			@ExampleObject(name = "40315 정지",
				value = "{\"code\":40315,\"message\":\"정지된 회원입니다.\",\"content\":null}")}))
	@PostMapping("/login")
	public ResponseEntity<ApiResponse<LoginResponse>> login(@Valid @RequestBody LoginRequest request) {
		return tokenResponse(authService.login(request.email(), request.password()));
	}

	@Operation(summary = "탈퇴 복구 (USER-07)",
		description = "로그인이 40316으로 막힌 이메일 회원이 탈퇴한 지 30일 안에 계정을 되살린다. 복구하면 로그인과 같은 토큰을 준다. "
			+ "정지된 회원은 복구만 되고 토큰 없이 40315로 응답한다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "복구 성공",
		useReturnTypeSchema = true,
		content = @Content(examples = @ExampleObject(value = "{\"code\":200,\"message\":null,"
			+ "\"content\":{\"accessToken\":\"eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.signature\"}}")))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
		description = "탈퇴 상태가 아니거나 30일이 지남, 입력값 오류",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "40014 복구할 수 없음",
			value = "{\"code\":40014,\"message\":\"복구할 수 없는 계정입니다.\",\"content\":null}")))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "이메일 또는 비밀번호가 틀림",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":40115,\"message\":\"이메일 또는 비밀번호가 올바르지 않습니다.\",\"content\":null}")))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "정지된 회원 (복구는 저장됨)",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":40315,\"message\":\"정지된 회원입니다.\",\"content\":null}")))
	@PostMapping("/restore")
	public ResponseEntity<ApiResponse<LoginResponse>> restore(@Valid @RequestBody LoginRequest request) {
		return tokenResponse(authService.restore(request.email(), request.password()));
	}

	@Operation(summary = "토큰 재발급 (AUTH-03)",
		description = "쿠키의 Refresh Token으로 Access Token과 Refresh Token을 모두 새로 받는다. 이전 Refresh Token은 다시 쓸 수 없다. "
			+ "쿠키는 로그인하면 브라우저가 저장하고 자동으로 보낸다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "재발급 성공",
		useReturnTypeSchema = true,
		content = @Content(examples = @ExampleObject(value = "{\"code\":200,\"message\":null,"
			+ "\"content\":{\"accessToken\":\"eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.signature\"}}")))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
		description = "Refresh Token이 없음·만료·미등록이거나, 이미 사용됨 (모든 기기에서 로그아웃)",
		content = @Content(examples = {
			@ExampleObject(name = "40116 없음·만료·미등록",
				value = "{\"code\":40116,\"message\":\"로그인이 만료되었습니다. 다시 로그인해 주세요.\",\"content\":null}"),
			@ExampleObject(name = "40117 이미 사용됨", value = "{\"code\":40117,"
				+ "\"message\":\"이미 사용된 토큰입니다. 보안을 위해 모든 기기에서 로그아웃했습니다.\",\"content\":null}")}))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "탈퇴 유예 중이거나 정지된 회원",
		content = @Content(examples = {
			@ExampleObject(name = "40316 탈퇴 유예",
				value = "{\"code\":40316,\"message\":\"탈퇴 유예 중인 회원입니다.\",\"content\":null}"),
			@ExampleObject(name = "40315 정지",
				value = "{\"code\":40315,\"message\":\"정지된 회원입니다.\",\"content\":null}")}))
	@PostMapping("/refresh")
	public ResponseEntity<ApiResponse<LoginResponse>> refresh(
		@Parameter(hidden = true) @CookieValue(name = RefreshTokenCookie.NAME, required = false) String refreshToken) {
		return tokenResponse(authService.refresh(refreshToken));
	}

	@Operation(summary = "로그아웃 (AUTH-04)",
		description = "현재 기기에서만 로그아웃한다. 쿠키의 Refresh Token을 지우고 쿠키를 만료시킨다. 쿠키가 없거나 이미 로그아웃했어도 성공이다. "
			+ "Access Token은 만료될 때까지(최대 30분) 쓸 수 있으므로 프론트에서 버린다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "로그아웃 성공",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":200,\"message\":null,\"content\":null}")))
	@PostMapping("/logout")
	public ResponseEntity<ApiResponse<Void>> logout(
		@Parameter(hidden = true) @CookieValue(name = RefreshTokenCookie.NAME, required = false) String refreshToken) {
		authService.logout(refreshToken);
		return ResponseEntity.ok()
			.header(HttpHeaders.SET_COOKIE, RefreshTokenCookie.expire().toString())
			.body(ApiResponse.ok());
	}

	private static ResponseEntity<ApiResponse<LoginResponse>> tokenResponse(IssuedTokens tokens) {
		return ResponseEntity.ok()
			.header(HttpHeaders.SET_COOKIE, RefreshTokenCookie.create(tokens.refreshToken()).toString())
			.body(ApiResponse.ok(new LoginResponse(tokens.accessToken())));
	}
}
