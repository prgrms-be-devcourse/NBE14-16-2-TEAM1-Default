package com.linkproject.link.event;

/**
 * 링크가 저장되었다는 이벤트. 트랜잭션이 커밋된 뒤 자동 보강(F-AI-01, #38)이 받아서 비동기로 처리한다.
 * 링크를 저장하는 곳(직접 추가 LINK-01, 일괄 저장 F-AI-04)마다 발행한다.
 *
 * @param linkId   저장된 링크 ID
 * @param memberId 링크 주인 (AI 사용량 기록과 추천 서랍 후보 조회에 쓴다)
 */
public record LinkCreatedEvent(Long linkId, Long memberId) {
}
