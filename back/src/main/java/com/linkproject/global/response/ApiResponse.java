package com.linkproject.global.response;

import com.linkproject.global.error.ErrorCode;

/**
 * 모든 API의 공통 응답 형식. {@code { "code": 200, "message": null, "content": {...} }}
 *
 * <ul>
 *   <li>성공: code는 HTTP 상태와 관계없이 항상 200 (생성 201일 때도 200), message는 null</li>
 *   <li>실패: code는 5자리 에러 코드(HTTP 상태 3자리 + 도메인 번호 2자리), message는 에러 메시지</li>
 *   <li>content는 실패 시 null이 원칙. 예외: 검증 실패(fieldErrors), 이동 중 URL 중복(conflicts)</li>
 * </ul>
 *
 * <pre>{@code
 * return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(linkDetail)); // 생성: HTTP 201
 * return ResponseEntity.ok(ApiResponse.ok(linkDetail));                               // 조회·수정: HTTP 200
 * return ResponseEntity.ok(ApiResponse.ok());                                         // 삭제: HTTP 200, content null
 * }</pre>
 */
public record ApiResponse<T>(int code, String message, T content) {

	private static final int SUCCESS_CODE = 200;

	public static <T> ApiResponse<T> ok(T content) {
		return new ApiResponse<>(SUCCESS_CODE, null, content);
	}

	public static ApiResponse<Void> ok() {
		return new ApiResponse<>(SUCCESS_CODE, null, null);
	}

	public static ApiResponse<Void> fail(ErrorCode errorCode) {
		return new ApiResponse<>(errorCode.getCode(), errorCode.getMessage(), null);
	}

	/** 실패인데 content가 필요한 경우(fieldErrors, conflicts)에만 사용한다. */
	public static <T> ApiResponse<T> fail(ErrorCode errorCode, T content) {
		return fail(errorCode, errorCode.getMessage(), content);
	}

	public static <T> ApiResponse<T> fail(ErrorCode errorCode, String message, T content) {
		return new ApiResponse<>(errorCode.getCode(), message, content);
	}
}
