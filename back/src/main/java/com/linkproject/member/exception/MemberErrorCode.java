package com.linkproject.member.exception;

import org.springframework.http.HttpStatus;

import com.linkproject.global.error.ErrorCode;

/**
 * 회원 에러 코드 (10~14번대). API 명세의 에러 코드 기준이며, 나머지 코드는 해당 기능의 이슈에서 추가한다.
 */
public enum MemberErrorCode implements ErrorCode {

	WRONG_PASSWORD(HttpStatus.BAD_REQUEST, 40010, "현재 비밀번호가 올바르지 않습니다."),
	SAME_PASSWORD(HttpStatus.BAD_REQUEST, 40011, "현재 비밀번호와 다른 비밀번호를 입력해 주세요."),
	WITHDRAWAL_NOT_ALLOWED(HttpStatus.BAD_REQUEST, 40013, "관리자는 탈퇴할 수 없습니다."),
	RESTORE_NOT_AVAILABLE(HttpStatus.BAD_REQUEST, 40014, "복구할 수 없는 계정입니다."),
	SOCIAL_MEMBER_NOT_ALLOWED(HttpStatus.FORBIDDEN, 40310, "소셜 로그인 회원은 사용할 수 없습니다."),
	DUPLICATE_EMAIL(HttpStatus.CONFLICT, 40910, "이미 사용 중인 이메일입니다.");

	private final HttpStatus httpStatus;
	private final int code;
	private final String message;

	MemberErrorCode(HttpStatus httpStatus, int code, String message) {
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
