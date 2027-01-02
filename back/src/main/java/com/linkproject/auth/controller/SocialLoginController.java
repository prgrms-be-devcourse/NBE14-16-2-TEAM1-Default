package com.linkproject.auth.controller;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.linkproject.auth.exception.AuthErrorCode;
import com.linkproject.auth.social.SocialLoginClient;
import com.linkproject.auth.social.SocialLoginService;
import com.linkproject.global.error.BusinessException;
import com.linkproject.global.error.CommonErrorCode;
import com.linkproject.global.error.ErrorCode;
import com.linkproject.member.entity.SocialProvider;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;

/**
 * 소셜 로그인 (AUTH-05). 브라우저가 화면째 이동하는 주소라서 JSON이 아니라 리다이렉트(302)로 응답한다.
 * 에러도 프론트 화면에서 안내할 수 있게 프론트의 콜백 주소에 코드를 붙여 보낸다.
 */
@Slf4j
@Tag(name = "Auth")
@RestController
@RequestMapping("/api/auth/oauth2/{provider}")
public class SocialLoginController {

	private static final String FRONT_CALLBACK_PATH = "/oauth/callback";
	private static final int STATE_BYTES = 32;

	private final SocialLoginClient socialLoginClient;
	private final SocialLoginService socialLoginService;
	private final String frontCallbackUri;
	private final SecureRandom secureRandom = new SecureRandom();

	/** 허용한 프론트 주소가 여러 개면 첫 번째 주소로 보낸다. */
	public SocialLoginController(SocialLoginClient socialLoginClient, SocialLoginService socialLoginService,
		@Value("${cors.allowed-origins}") List<String> frontendOrigins) {
		this.socialLoginClient = socialLoginClient;
		this.socialLoginService = socialLoginService;
		this.frontCallbackUri = frontendOrigins.getFirst() + FRONT_CALLBACK_PATH;
	}

	@Operation(summary = "소셜 로그인 (AUTH-05)",
		description = "프론트는 fetch로 부르지 않고 이 주소로 화면을 이동한다. 소셜 로그인 페이지로 보내며, "
			+ "로그인이 끝나면 프론트의 /oauth/callback으로 돌아온다.")
	@ApiResponse(responseCode = "302", description = "소셜 로그인 페이지로 이동", content = @Content,
		headers = @Header(name = HttpHeaders.LOCATION, schema = @Schema(type = "string",
			example = "https://kauth.kakao.com/oauth/authorize?response_type=code&client_id=...&state=...")))
	@ApiResponse(responseCode = "400", description = "지원하지 않는 소셜 서비스",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":40001,\"message\":\"요청 값의 타입이 올바르지 않습니다.\",\"content\":null}")))
	@GetMapping
	public ResponseEntity<Void> start(
		@Parameter(description = "kakao 또는 google", example = "kakao") @PathVariable String provider) {
		SocialProvider socialProvider = parse(provider);
		String state = createState();
		try {
			return redirect(socialLoginClient.getAuthorizeUri(socialProvider, state), SocialStateCookie.create(state));
		} catch (BusinessException exception) {
			return redirectWithError(exception.getErrorCode());
		}
	}

	@Operation(summary = "소셜 로그인 콜백 (AUTH-05)",
		description = "소셜 서비스가 호출한다. 처음이면 가입시키고 로그인한 뒤 프론트의 /oauth/callback으로 보낸다. "
			+ "성공하면 refreshToken 쿠키를 주므로 프론트는 /api/auth/refresh로 Access Token을 받는다. "
			+ "실패하면 주소에 ?error={code}를 붙인다. 40019 이메일을 받지 못함, 40910 이미 가입한 이메일, "
			+ "40118 취소했거나 인증 실패, 40014 탈퇴한 지 30일이 지남, 40316 탈퇴 유예 중, 40315 정지된 회원.")
	@ApiResponse(responseCode = "302", description = "프론트의 /oauth/callback으로 이동", content = @Content,
		headers = @Header(name = HttpHeaders.LOCATION, schema = @Schema(type = "string",
			example = "http://localhost:3000/oauth/callback?error=40118")))
	@ApiResponse(responseCode = "400", description = "지원하지 않는 소셜 서비스",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":40001,\"message\":\"요청 값의 타입이 올바르지 않습니다.\",\"content\":null}")))
	@GetMapping("/callback")
	public ResponseEntity<Void> callback(
		@Parameter(description = "kakao 또는 google", example = "kakao") @PathVariable String provider,
		@Parameter(description = "소셜 서비스의 인가 코드. 사용자가 취소하면 없다")
		@RequestParam(required = false) String code,
		@RequestParam(required = false) String state,
		@Parameter(hidden = true)
		@CookieValue(name = SocialStateCookie.NAME, required = false) String savedState) {
		SocialProvider socialProvider = parse(provider);
		try {
			if (!isSameState(savedState, state) || code == null || code.isBlank()) {
				throw new BusinessException(AuthErrorCode.SOCIAL_AUTH_FAILED);
			}
			String refreshToken = socialLoginService.login(socialProvider, code);
			return redirect(URI.create(frontCallbackUri), SocialStateCookie.expire(),
				RefreshTokenCookie.create(refreshToken));
		} catch (BusinessException exception) {
			return redirectWithError(exception.getErrorCode());
		} catch (RuntimeException exception) {
			log.error("소셜 로그인 중 예상하지 못한 오류", exception);
			return redirectWithError(CommonErrorCode.INTERNAL_ERROR);
		}
	}

	/** URL에는 소문자만 쓴다. 지원하지 않는 값이면 다른 Enum 값과 같게 INVALID_TYPE이다. */
	private static SocialProvider parse(String provider) {
		return Arrays.stream(SocialProvider.values())
			.filter(value -> value.name().toLowerCase(Locale.ROOT).equals(provider))
			.findFirst()
			.orElseThrow(() -> new BusinessException(CommonErrorCode.INVALID_TYPE));
	}

	private String createState() {
		byte[] bytes = new byte[STATE_BYTES];
		secureRandom.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	private static boolean isSameState(String saved, String received) {
		return saved != null && !saved.isBlank() && received != null && MessageDigest.isEqual(
			saved.getBytes(StandardCharsets.UTF_8), received.getBytes(StandardCharsets.UTF_8));
	}

	private ResponseEntity<Void> redirectWithError(ErrorCode errorCode) {
		return redirect(URI.create(frontCallbackUri + "?error=" + errorCode.getCode()), SocialStateCookie.expire());
	}

	private static ResponseEntity<Void> redirect(URI location, ResponseCookie... cookies) {
		return ResponseEntity.status(HttpStatus.FOUND)
			.location(location)
			.header(HttpHeaders.SET_COOKIE, Arrays.stream(cookies).map(ResponseCookie::toString).toArray(String[]::new))
			.build();
	}
}
