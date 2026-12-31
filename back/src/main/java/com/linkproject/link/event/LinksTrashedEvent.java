package com.linkproject.link.event;

import java.util.List;

public record LinksTrashedEvent(List<Long> linkIds) {
}
