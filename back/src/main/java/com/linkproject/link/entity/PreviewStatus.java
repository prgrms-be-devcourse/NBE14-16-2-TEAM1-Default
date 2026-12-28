package com.linkproject.link.entity;

/**
 * 링크 자동 보강(페이지를 가져와 비워 둔 제목 채우기) 진행 상태.
 */
public enum PreviewStatus {
	/** 저장 직후, 아직 보강하지 않음 */
	PENDING,
	/** 보강 완료 */
	DONE,
	/** 보강 실패. 링크 자체는 그대로 남는다 */
	FAILED
}
