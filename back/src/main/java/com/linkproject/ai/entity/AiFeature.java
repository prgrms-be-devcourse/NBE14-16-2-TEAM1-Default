package com.linkproject.ai.entity;

/**
 * LLM을 호출한 기능. ai_usage_log.feature에 저장한다.
 *
 * <p>ERD는 ENRICH/AGENT/BRIEFING이지만, 정보 새로고침(F-AI-03)에만 분당 5회 한도가 있어서
 * 링크 저장 시 자동 보강(ENRICH)과 구분하려고 REFRESH를 따로 둔다.
 */
public enum AiFeature {

	/** 링크 자동 보강 (#38). 링크 저장 때마다 자동으로 실행되어 한도 없음 */
	ENRICH,
	/** 링크 정보 새로고침 (#40) */
	REFRESH,
	/** 에이전트 대화 (#43) */
	AGENT,
	/** 브리핑 (#47) */
	BRIEFING
}
