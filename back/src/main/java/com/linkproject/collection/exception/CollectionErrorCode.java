package com.linkproject.collection.exception;

import org.springframework.http.HttpStatus;

import com.linkproject.global.error.ErrorCode;

/**
 * 서랍 에러 코드 (20~29번대). 기능 명세 6-5 기준.
 * COLLECTION_NOT_FOUND는 API 명세(공통 / 링크) 2-3 확정값이고, 나머지는 서랍 담당이 확정한 값이다 (D-31).
 * 메시지는 팀 용어 "서랍"으로 쓴다. API 명세의 "저장소"는 예전 용어다.
 */
public enum CollectionErrorCode implements ErrorCode {

	DEFAULT_COLLECTION_NOT_DELETABLE(HttpStatus.BAD_REQUEST, 40020, "미분류 서랍은 삭제할 수 없습니다."),
	LINK_ACTION_REQUIRED(HttpStatus.BAD_REQUEST, 40021, "서랍 안의 링크를 어떻게 처리할지 선택해야 합니다."),
	COLLECTION_NOT_FOUND(HttpStatus.NOT_FOUND, 40420, "서랍을 찾을 수 없습니다."),
	DUPLICATE_COLLECTION_NAME(HttpStatus.CONFLICT, 40920, "이미 같은 이름의 서랍이 있습니다."),
	COLLECTION_LIMIT_EXCEEDED(HttpStatus.CONFLICT, 40921, "서랍은 100개까지 만들 수 있습니다.");

	private final HttpStatus httpStatus;
	private final int code;
	private final String message;

	CollectionErrorCode(HttpStatus httpStatus, int code, String message) {
		this.httpStatus = httpStatus;
		this.code = code;
		this.message = message;
	}

	@Override
	public HttpStatus getHttpStatus() {
		return httpStatus;
	}

	@Override
	public int getCode() {
		return code;
	}

	@Override
	public String getMessage() {
		return message;
	}
}
