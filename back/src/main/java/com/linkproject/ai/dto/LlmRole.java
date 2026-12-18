package com.linkproject.ai.dto;

/** LLM에 보내는 메시지의 역할. TOOL은 Tool 실행 결과를 LLM에 돌려줄 때 쓴다. */
public enum LlmRole {
	SYSTEM,
	USER,
	ASSISTANT,
	TOOL
}
