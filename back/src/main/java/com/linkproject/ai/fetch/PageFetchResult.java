package com.linkproject.ai.fetch;

/**
 * 페이지 가져오기 결과. 실패도 예외가 아니라 결과로 돌려줘서 링크 저장으로 번지지 않게 한다.
 *
 * @param title 페이지 제목. 성공했지만 제목이 없으면 빈 문자열, 실패면 null
 * @param text 본문 앞부분 (공백 정리 후 최대 길이까지). 실패면 null
 * @param failure 실패 사유. 성공이면 null
 */
public record PageFetchResult(String title, String text, PageFetchFailure failure) {

	public static PageFetchResult success(String title, String text) {
		return new PageFetchResult(title, text, null);
	}

	public static PageFetchResult failure(PageFetchFailure failure) {
		return new PageFetchResult(null, null, failure);
	}

	public boolean isSuccess() {
		return failure == null;
	}
}
