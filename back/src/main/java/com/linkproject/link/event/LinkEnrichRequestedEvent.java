package com.linkproject.link.event;

/**
 * 링크를 보강해 달라는 이벤트. 트랜잭션이 커밋된 뒤 자동 보강이 받아서 비동기로 처리한다.
 * 링크를 새로 저장할 때(LINK-01)와 URL을 바꿨을 때(LINK-04) 발행한다.
 *
 * @param linkId 보강할 링크 ID
 */
public record LinkEnrichRequestedEvent(Long linkId) {
}
