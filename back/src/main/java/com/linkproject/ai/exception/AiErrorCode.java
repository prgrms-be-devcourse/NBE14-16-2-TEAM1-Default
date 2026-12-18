package com.linkproject.ai.exception;

import org.springframework.http.HttpStatus;

import com.linkproject.global.error.ErrorCode;

/**
 * AI(보강·LLM) 에러 코드 (50~59번대). 기능 명세 6-5의 가정값을 AI 담당이 확정한 값이다 (D-31).
 */
public enum AiErrorCode implements ErrorCode {

	NO_SUGGESTION(HttpStatus.CONFLICT, 40950, "적용할 서랍 추천이 없습니다."),
	AI_RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, 42950, "AI 기능 호출 한도를 초과했습니다. 잠시 후 다시 시도해 주세요."),
	LLM_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, 50350, "AI 응답을 받지 못했습니다. 잠시 후 다시 시도해 주세요.");

	private final HttpStatus httpStatus;
	private final int code;
	private final String message;

	AiErrorCode(HttpStatus httpStatus, int code, String message) {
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
