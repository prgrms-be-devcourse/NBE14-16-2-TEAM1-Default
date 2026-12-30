package com.linkproject.link.preview;

/**
 * 페이지 가져오기 결과. 실패도 예외가 아니라 결과로 돌려줘서 링크 저장으로 번지지 않게 한다.
 *
 * @param title 페이지 제목. 없거나 실패면 null
 * @param description 페이지 설명. 없거나 실패면 null
 * @param thumbnailUrl 썸네일의 http·https 절대 주소. 없거나 실패면 null
 * @param failure 실패 사유. 성공이면 null
 */
public record PageFetchResult(String title, String description, String thumbnailUrl, PageFetchFailure failure) {

	public static PageFetchResult success(String title, String description, String thumbnailUrl) {
		return new PageFetchResult(title, description, thumbnailUrl, null);
	}

	public static PageFetchResult failure(PageFetchFailure failure) {
		return new PageFetchResult(null, null, null, failure);
	}

	public boolean isSuccess() {
		return failure == null;
	}
}
