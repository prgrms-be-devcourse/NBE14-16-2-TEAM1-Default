package com.linkproject.ai.dto;

/**
 * LLM에 알려 주는 Tool 정의. 에이전트(#43)가 searchLinks 같은 Tool을 이 형태로 등록한다.
 *
 * @param name Tool 이름
 * @param description LLM이 언제 쓸지 판단하는 설명
 * @param parametersJsonSchema 인자 형식 (JSON Schema 문자열)
 */
public record LlmTool(String name, String description, String parametersJsonSchema) {
}
