package com.linkproject.link.event;

/**
 * 링크의 제목·설명·썸네일을 가져와 달라는 이벤트. 트랜잭션이 커밋된 뒤 비동기로 처리한다.
 * 링크를 새로 저장할 때(LINK-01)와 URL을 바꿨을 때(LINK-04) 발행한다.
 *
 * @param linkId 링크 ID
 */
public record LinkPreviewRequestedEvent(Long linkId) {
}
