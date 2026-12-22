package com.linkproject.ai.enrich;

/**
 * 자동 보강 LLM 답변을 정리한 값.
 *
 * @param title      LLM이 붙인 제목. 없으면 null
 * @param summary    3줄 이하 요약 (줄바꿈으로 구분). 비어 있지 않다
 * @param collection 추천 서랍 이름. 없으면 null
 */
public record EnrichAnswer(String title, String summary, String collection) {
}
