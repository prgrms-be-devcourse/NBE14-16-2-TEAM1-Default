package com.linkproject.link.entity;

/**
 * 원문에서 제목·설명·썸네일을 가져오는 진행 상태 (LINK-14).
 */
public enum PreviewStatus {
	/** 저장하거나 URL을 바꾼 직후, 아직 가져오지 않음 */
	PENDING,
	/** 가져옴 */
	DONE,
	/** 가져오지 못함. 링크 자체는 그대로 남는다 */
	FAILED
}
