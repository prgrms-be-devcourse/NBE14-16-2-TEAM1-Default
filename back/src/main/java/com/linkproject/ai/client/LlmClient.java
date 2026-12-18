package com.linkproject.ai.client;

import java.util.List;

import com.linkproject.ai.dto.LlmMessage;
import com.linkproject.ai.dto.LlmResponse;
import com.linkproject.ai.dto.LlmTool;

/**
 * LLM 호출 추상화 (F-BASE-03). 자동 보강·에이전트·브리핑이 모두 이 인터페이스로만 LLM을 부른다.
 *
 * <ul>
 *   <li>구현은 설정값 {@code ai.llm.provider}로 고른다. 기본값 fake는 {@link FakeLlmClient}이며 API 키 없이 동작한다</li>
 *   <li>실제 LLM 구현은 P1-A(#38)에서 이 인터페이스를 구현하는 클래스로 추가한다 (Spring AI 2.x 후보)</li>
 *   <li>실제 구현은 호출 실패·시간 초과(20초) 시 {@code BusinessException(AiErrorCode.LLM_UNAVAILABLE)}을 던진다</li>
 *   <li>토큰 사용량은 응답의 {@link com.linkproject.ai.dto.LlmUsage}로 돌려주고, 기록은 AI 사용량(#36)에서 한다</li>
 * </ul>
 *
 * <pre>{@code
 * LlmResponse response = llmClient.chat(List.of(
 *     LlmMessage.system("링크를 3줄로 요약한다."),
 *     LlmMessage.user(pageText)));
 * }</pre>
 */
public interface LlmClient {

	/**
	 * 대화 메시지와 사용할 수 있는 Tool 목록을 보내고 답변을 받는다.
	 *
	 * @param messages 순서대로 쌓인 대화. 비어 있으면 안 된다
	 * @param tools LLM이 호출을 요청할 수 있는 Tool. 없으면 빈 목록
	 * @return 답변 본문 또는 Tool 호출 요청, 토큰 사용량
	 */
	LlmResponse chat(List<LlmMessage> messages, List<LlmTool> tools);

	/** Tool 없이 답변만 받는다 (요약·브리핑 등). */
	default LlmResponse chat(List<LlmMessage> messages) {
		return chat(messages, List.of());
	}
}
