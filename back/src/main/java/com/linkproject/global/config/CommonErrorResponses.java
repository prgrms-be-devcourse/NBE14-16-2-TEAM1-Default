package com.linkproject.global.config;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.linkproject.auth.exception.AuthErrorCode;
import com.linkproject.global.error.CommonErrorCode;
import com.linkproject.global.error.ErrorCode;
import com.linkproject.global.error.FieldErrorsContent;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.examples.Example;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.responses.ApiResponse;

/**
 * 여러 API가 똑같이 돌려주는 에러 응답의 Swagger 예시. 코드와 메시지는 에러 코드 enum에서 가져온다.
 *
 * <p>Controller가 같은 HTTP 상태의 응답을 직접 적었으면 그 응답을 그대로 둔다.
 */
final class CommonErrorResponses {

	private static final String INVALID_INPUT = "InvalidInput";
	private static final String UNAUTHORIZED = "Unauthorized";
	private static final String SUSPENDED = "Suspended";

	private CommonErrorResponses() {
	}

	/** 문서의 components에 공통 응답을 한 번만 등록한다. */
	static void register(Components components) {
		Object fieldErrors = new FieldErrorsContent(
			List.of(new FieldErrorsContent.FieldErrorItem("필드 이름", "잘못된 이유")));
		components
			.addResponses(INVALID_INPUT, response("입력값 오류", CommonErrorCode.INVALID_INPUT, fieldErrors))
			.addResponses(UNAUTHORIZED, response("토큰이 없거나 만료·위조됨", CommonErrorCode.UNAUTHORIZED, null))
			.addResponses(SUSPENDED, response("정지된 회원", AuthErrorCode.USER_SUSPENDED, null));

		Content unauthorized = components.getResponses().get(UNAUTHORIZED).getContent();
		addExample(unauthorized, CommonErrorCode.TOKEN_EXPIRED, null);
		addExample(unauthorized, CommonErrorCode.INVALID_TOKEN, null);
	}

	/** 요청 본문이 있으면 400, 토큰이 필요하면 401·403을 붙인다. */
	static void addTo(Operation operation, boolean tokenRequired) {
		if (operation.getRequestBody() != null) {
			addIfAbsent(operation, "400", INVALID_INPUT);
		}
		if (tokenRequired) {
			addIfAbsent(operation, "401", UNAUTHORIZED);
			addIfAbsent(operation, "403", SUSPENDED);
		}
	}

	private static void addIfAbsent(Operation operation, String status, String name) {
		if (!operation.getResponses().containsKey(status)) {
			operation.getResponses().addApiResponse(status, new ApiResponse().$ref(name));
		}
	}

	private static ApiResponse response(String description, ErrorCode errorCode, Object content) {
		Content body = new Content().addMediaType("application/json", new MediaType());
		addExample(body, errorCode, content);
		return new ApiResponse().description(description).content(body);
	}

	private static void addExample(Content body, ErrorCode errorCode, Object content) {
		Map<String, Object> value = new LinkedHashMap<>();
		value.put("code", errorCode.getCode());
		value.put("message", errorCode.getMessage());
		value.put("content", content);
		body.get("application/json").addExamples(errorCode.getCode() + " " + errorCode.getMessage(),
			new Example().value(value));
	}
}
