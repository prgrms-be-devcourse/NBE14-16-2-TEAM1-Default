package com.linkproject.ai.dto;

import java.util.List;

/**
 * LLM 답변. Tool 호출을 요청했으면 toolCalls가 채워지고, 호출한 쪽이 Tool을 실행해 결과를 다시 보낸다 (#43).
 *
 * @param content 답변 본문. Tool 호출만 요청했으면 null일 수 있다
 * @param toolCalls 요청한 Tool 호출 (없으면 빈 목록)
 * @param usage 토큰 사용량
 */
public record LlmResponse(String content, List<LlmToolCall> toolCalls, LlmUsage usage) {

	public LlmResponse {
		toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
	}

	public boolean hasToolCalls() {
		return !toolCalls.isEmpty();
	}
}
