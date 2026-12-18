package com.linkproject.ai.dto;

/**
 * LLM이 요청한 Tool 호출 하나.
 *
 * @param id 호출 ID. Tool 결과 메시지({@link LlmMessage#tool})에 같은 값을 넣어 짝을 맞춘다
 * @param name 호출할 Tool 이름 (예: searchLinks)
 * @param argumentsJson Tool 인자 JSON 문자열
 */
public record LlmToolCall(String id, String name, String argumentsJson) {
}
