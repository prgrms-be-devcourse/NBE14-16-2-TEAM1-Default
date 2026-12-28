package com.linkproject.tag.exception;

import org.springframework.http.HttpStatus;

import com.linkproject.global.error.ErrorCode;

/** 태그 에러 코드 (80~89번대). API 명세의 에러 코드 기준. */
public enum TagErrorCode implements ErrorCode {

	TAG_NOT_FOUND(HttpStatus.NOT_FOUND, 40480, "태그를 찾을 수 없습니다."),
	DUPLICATE_TAG_NAME(HttpStatus.CONFLICT, 40980, "이미 같은 이름의 태그가 있습니다."),
	TAG_LIMIT_EXCEEDED(HttpStatus.CONFLICT, 40981, "태그는 50개까지 만들 수 있습니다.");

	private final HttpStatus httpStatus;
	private final int code;
	private final String message;

	TagErrorCode(HttpStatus httpStatus, int code, String message) {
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
