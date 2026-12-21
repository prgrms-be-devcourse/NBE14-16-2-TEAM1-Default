package com.linkproject.link.entity;

/**
 * 링크가 어떤 경로로 저장됐는지.
 */
public enum LinkSource {
	/** 회원이 직접 추가 (F-LINK-01) */
	MANUAL,
	/** 글에서 링크 추출·일괄 저장 (F-AI-04) */
	IMPORT,
	/** 에이전트 제안을 승인해 저장 (F-AGT-05) */
	AGENT
}
