package com.linkproject.link.event;

import java.util.List;

/** 링크를 완전히 지우기 직전에 발행한다. 링크를 참조하는 행을 받는 쪽에서 같은 트랜잭션으로 지운다. */
public record LinksDeletedEvent(List<Long> linkIds) {
}
