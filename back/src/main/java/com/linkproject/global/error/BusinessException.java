package com.linkproject.global.error;

/**
 * 서비스에서 던지는 도메인 예외. 전역 예외 처리기가 {@link ErrorCode}를 보고 HTTP 상태와 응답을 만든다.
 *
 * <pre>{@code
 * throw new BusinessException(LinkErrorCode.LINK_NOT_FOUND);
 *
 * // 상황에 따라 문구가 달라지는 경우. code와 HTTP 상태는 그대로다
 * throw BusinessException.withMessage(AuthErrorCode.RESEND_LIMIT_EXCEEDED, "10시 30분 이후에 다시 요청해 주세요.");
 *
 * // 입력값 검증 실패(40000)를 직접 던지는 경우. 실패 응답의 content는 fieldErrors에만 쓴다
 * throw new BusinessException(CommonErrorCode.INVALID_INPUT, new FieldErrorsContent(fieldErrors));
 * }</pre>
 */
public class BusinessException extends RuntimeException {

	private final ErrorCode errorCode;
	private final FieldErrorsContent content;

	public BusinessException(ErrorCode errorCode) {
		this(errorCode, null);
	}

	public BusinessException(ErrorCode errorCode, FieldErrorsContent content) {
		this(errorCode, errorCode.getMessage(), content);
	}

	private BusinessException(ErrorCode errorCode, String message, FieldErrorsContent content) {
		super(message);
		this.errorCode = errorCode;
		this.content = content;
	}

	public static BusinessException withMessage(ErrorCode errorCode, String message) {
		return new BusinessException(errorCode, message, null);
	}

	public ErrorCode getErrorCode() {
		return errorCode;
	}

	/** 실패 응답의 content. 대부분 null이다. */
	public FieldErrorsContent getContent() {
		return content;
	}
}
