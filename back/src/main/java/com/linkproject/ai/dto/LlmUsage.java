package com.linkproject.ai.dto;

/** 호출 한 번의 토큰 사용량. ai_usage_log(prompt_tokens, completion_tokens)에 그대로 기록한다. */
public record LlmUsage(int promptTokens, int completionTokens) {

	public int totalTokens() {
		return promptTokens + completionTokens;
	}
}
