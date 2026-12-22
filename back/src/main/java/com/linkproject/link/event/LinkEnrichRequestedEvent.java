package com.linkproject.link.event;

/**
 * 링크를 보강해 달라는 이벤트. 트랜잭션이 커밋된 뒤 자동 보강(F-AI-01, #38)이 받아서 비동기로 처리한다.
 * 링크를 새로 저장할 때(직접 추가 LINK-01, 일괄 저장 F-AI-04)와 URL을 바꿨을 때(LINK-04) 발행한다.
 *
 * @param linkId   보강할 링크 ID
 * @param memberId 링크 주인 (AI 사용량 기록과 추천 서랍 후보 조회에 쓴다)
 */
public record LinkEnrichRequestedEvent(Long linkId, Long memberId) {
}
