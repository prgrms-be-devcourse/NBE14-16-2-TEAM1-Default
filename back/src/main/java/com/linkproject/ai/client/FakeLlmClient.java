package com.linkproject.ai.client;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.linkproject.ai.dto.LlmMessage;
import com.linkproject.ai.dto.LlmResponse;
import com.linkproject.ai.dto.LlmRole;
import com.linkproject.ai.dto.LlmTool;
import com.linkproject.ai.dto.LlmUsage;

/**
 * API 키 없이 쓰는 고정 응답 LLM. 설정값 {@code ai.llm.provider}가 없거나 fake일 때 사용한다.
 *
 * <ul>
 *   <li>답변: 마지막 사용자 메시지를 {@value #RESPONSE_PREFIX} 뒤에 붙여 그대로 돌려준다</li>
 *   <li>시스템 메시지에 JSON 답변 예시 줄(중괄호로 시작하고 끝나는 줄)이 있으면 그 예시를 그대로 답한다.
 *   JSON으로 답해야 하는 기능(자동 보강 등)이 로컬에서도 성공 흐름으로 돌게 하려는 것이다</li>
 *   <li>Tool은 호출하지 않는다. Tool 호출 흐름 테스트용 응답은 에이전트(#43)에서 필요할 때 추가한다</li>
 *   <li>토큰 사용량은 실제 토큰 대신 글자 수로 흉내 낸다. 같은 입력이면 항상 같은 값이다</li>
 * </ul>
 */
@Component
@ConditionalOnProperty(name = "ai.llm.provider", havingValue = "fake", matchIfMissing = true)
public class FakeLlmClient implements LlmClient {

	public static final String RESPONSE_PREFIX = "[Fake 응답] ";

	@Override
	public LlmResponse chat(List<LlmMessage> messages, List<LlmTool> tools) {
		if (messages == null || messages.isEmpty()) {
			throw new IllegalArgumentException("LLM에 보낼 메시지가 없습니다.");
		}

		String content = jsonExample(messages).orElseGet(() -> RESPONSE_PREFIX + lastUserContent(messages));
		LlmUsage usage = new LlmUsage(countCharacters(messages), content.length());
		return new LlmResponse(content, List.of(), usage);
	}

	/** 시스템 메시지에서 JSON 답변 예시 줄을 찾는다. */
	private Optional<String> jsonExample(List<LlmMessage> messages) {
		return messages.stream()
				.filter(message -> message.role() == LlmRole.SYSTEM && message.content() != null)
				.flatMap(message -> message.content().lines())
				.map(String::strip)
				.filter(line -> line.startsWith("{") && line.endsWith("}"))
				.findFirst();
	}

	private String lastUserContent(List<LlmMessage> messages) {
		for (int i = messages.size() - 1; i >= 0; i--) {
			LlmMessage message = messages.get(i);
			if (message.role() == LlmRole.USER) {
				return Objects.requireNonNullElse(message.content(), "");
			}
		}
		return "";
	}

	private int countCharacters(List<LlmMessage> messages) {
		return messages.stream()
				.map(LlmMessage::content)
				.filter(Objects::nonNull)
				.mapToInt(String::length)
				.sum();
	}
}
