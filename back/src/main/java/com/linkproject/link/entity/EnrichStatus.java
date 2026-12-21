package com.linkproject.link.entity;

/**
 * AI 보강(제목·요약·추천 서랍 채우기) 진행 상태. 보강 자체는 P1-A(F-AI-01)에서 구현한다.
 */
public enum EnrichStatus {
	/** 저장 직후, 아직 보강하지 않음 */
	PENDING,
	/** 보강 완료 */
	DONE,
	/** 보강 실패 (사유는 enrichError). 링크 자체는 그대로 남는다 */
	FAILED
}
