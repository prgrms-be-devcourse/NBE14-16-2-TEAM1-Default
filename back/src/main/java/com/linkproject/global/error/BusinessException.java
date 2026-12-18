package com.linkproject.global.error;

/**
 * 서비스에서 던지는 도메인 예외. 전역 예외 처리기가 {@link ErrorCode}를 보고 HTTP 상태와 응답을 만든다.
 *
 * <pre>{@code
 * throw new BusinessException(LinkErrorCode.LINK_NOT_FOUND);
 *
 * // 실패 응답에 content가 필요한 경우 (예: 이동 중 URL 중복 → conflicts)
 * throw new BusinessException(LinkErrorCode.DUPLICATE_LINK_URL, Map.of("conflicts", conflicts));
 * }</pre>
 */
public class BusinessException extends RuntimeException {

	private final ErrorCode errorCode;
	private final Object content;

	public BusinessException(ErrorCode errorCode) {
		this(errorCode, null);
	}

	public BusinessException(ErrorCode errorCode, Object content) {
		super(errorCode.getMessage());
		this.errorCode = errorCode;
		this.content = content;
	}

	public ErrorCode getErrorCode() {
		return errorCode;
	}

	/** 실패 응답의 content. 대부분 null이다. */
	public Object getContent() {
		return content;
	}
}
