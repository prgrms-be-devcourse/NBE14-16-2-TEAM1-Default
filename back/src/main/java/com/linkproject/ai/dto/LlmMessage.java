package com.linkproject.ai.dto;

import java.util.List;

/**
 * LLM에 보내는 메시지 하나. 생성은 정적 메서드(system, user, assistant, tool)를 쓴다.
 *
 * @param role 역할
 * @param content 본문. Tool 호출만 있는 ASSISTANT 메시지는 null일 수 있다
 * @param toolCalls ASSISTANT가 요청한 Tool 호출 (없으면 빈 목록)
 * @param toolCallId TOOL 메시지가 어느 호출의 결과인지 (TOOL이 아니면 null)
 */
public record LlmMessage(LlmRole role, String content, List<LlmToolCall> toolCalls, String toolCallId) {

	public LlmMessage {
		toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
	}

	public static LlmMessage system(String content) {
		return new LlmMessage(LlmRole.SYSTEM, content, List.of(), null);
	}

	public static LlmMessage user(String content) {
		return new LlmMessage(LlmRole.USER, content, List.of(), null);
	}

	public static LlmMessage assistant(String content) {
		return new LlmMessage(LlmRole.ASSISTANT, content, List.of(), null);
	}

	/** LLM이 Tool 호출을 요청한 답변을 대화 기록에 다시 넣을 때 쓴다. */
	public static LlmMessage assistant(String content, List<LlmToolCall> toolCalls) {
		return new LlmMessage(LlmRole.ASSISTANT, content, toolCalls, null);
	}

	/** Tool 실행 결과(JSON 문자열)를 LLM에 돌려준다. */
	public static LlmMessage tool(String toolCallId, String resultJson) {
		return new LlmMessage(LlmRole.TOOL, resultJson, List.of(), toolCallId);
	}
}
