package com.linkproject.global.config;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
 * <p>Controller가 같은 HTTP 상태의 응답을 직접 적었으면 그 내용은 그대로 두고, 빠진 공통 예시만 옆에 추가한다.
 */
final class CommonErrorResponses {

	private static final String JSON = "application/json";
	private static final Pattern CODE_AND_MESSAGE = Pattern.compile("\"code\":(\\d+),\"message\":\"([^\"]*)\"");

	private static final String INVALID_INPUT = "InvalidInput";
	private static final String UNAUTHORIZED = "Unauthorized";
	private static final String MEMBER_BLOCKED = "MemberBlocked";
	private static final String ADMIN_ONLY = "AdminOnly";

	private CommonErrorResponses() {
	}

	/** 문서의 components에 공통 응답을 한 번만 등록한다. */
	static void register(Components components) {
		Object fieldErrors = new FieldErrorsContent(
			List.of(new FieldErrorsContent.FieldErrorItem("필드 이름", "잘못된 이유")));
		components
			.addResponses(INVALID_INPUT, response("입력값 오류", CommonErrorCode.INVALID_INPUT, fieldErrors))
			.addResponses(UNAUTHORIZED, response("토큰이 없거나 만료·위조됨", CommonErrorCode.UNAUTHORIZED, null))
			.addResponses(MEMBER_BLOCKED, response("탈퇴 유예 중이거나 정지된 회원", AuthErrorCode.WITHDRAWAL_PENDING, null))
			.addResponses(ADMIN_ONLY,
				response("관리자가 아니거나, 탈퇴 유예 중이거나 정지된 회원", AuthErrorCode.WITHDRAWAL_PENDING, null));

		Content unauthorized = components.getResponses().get(UNAUTHORIZED).getContent();
		addExample(unauthorized, CommonErrorCode.TOKEN_EXPIRED, null);
		addExample(unauthorized, CommonErrorCode.INVALID_TOKEN, null);
		addExample(components.getResponses().get(MEMBER_BLOCKED).getContent(), AuthErrorCode.USER_SUSPENDED, null);

		Content adminOnly = components.getResponses().get(ADMIN_ONLY).getContent();
		addExample(adminOnly, AuthErrorCode.USER_SUSPENDED, null);
		addExample(adminOnly, CommonErrorCode.FORBIDDEN, null);
	}

	/** 요청 본문이 있으면 400, 토큰이 필요하면 401·403을 붙인다. 관리자 API의 403에는 40300도 넣는다. */
	static void addTo(Operation operation, boolean tokenRequired, boolean adminOnly, Components components) {
		if (operation.getRequestBody() != null) {
			add(operation, "400", INVALID_INPUT, components);
		}
		if (tokenRequired) {
			add(operation, "401", UNAUTHORIZED, components);
			add(operation, "403", adminOnly ? ADMIN_ONLY : MEMBER_BLOCKED, components);
		}
	}

	private static void add(Operation operation, String status, String name, Components components) {
		ApiResponse declared = operation.getResponses().get(status);
		if (declared == null) {
			operation.getResponses().addApiResponse(status, new ApiResponse().$ref(name));
			return;
		}
		if (declared.getContent() != null) {
			Map<String, Example> commonExamples = components.getResponses().get(name).getContent()
				.get(JSON).getExamples();
			declared.getContent().values().forEach(mediaType -> addMissingExamples(mediaType, commonExamples));
		}
	}

	private static void addMissingExamples(MediaType mediaType, Map<String, Example> commonExamples) {
		String declared = mediaType.getExample() + " " + mediaType.getExamples();
		commonExamples.forEach((name, example) -> {
			// 예시 이름은 "40000 메시지" 형식이다
			String code = name.substring(0, name.indexOf(' '));
			if (!declared.contains("\"code\":" + code)) {
				moveSingleExample(mediaType);
				mediaType.addExamples(name, example);
			}
		});
	}

	/** example(하나)과 examples(여러 개)는 함께 쓸 수 없으므로, 하나만 적은 예시를 examples로 옮긴다. */
	private static void moveSingleExample(MediaType mediaType) {
		Object single = mediaType.getExample();
		if (single == null) {
			return;
		}
		Matcher matcher = CODE_AND_MESSAGE.matcher(single.toString());
		String name = matcher.find() ? matcher.group(1) + " " + matcher.group(2) : "예시";
		mediaType.addExamples(name, new Example().value(single));
		mediaType.setExample(null);
		mediaType.setExampleSetFlag(false); // 끄지 않으면 "example": null이 문서에 남는다
	}

	private static ApiResponse response(String description, ErrorCode errorCode, Object content) {
		Content body = new Content().addMediaType(JSON, new MediaType());
		addExample(body, errorCode, content);
		return new ApiResponse().description(description).content(body);
	}

	private static void addExample(Content body, ErrorCode errorCode, Object content) {
		Map<String, Object> value = new LinkedHashMap<>();
		value.put("code", errorCode.getCode());
		value.put("message", errorCode.getMessage());
		value.put("content", content);
		body.get(JSON).addExamples(errorCode.getCode() + " " + errorCode.getMessage(),
			new Example().value(value));
	}
}
