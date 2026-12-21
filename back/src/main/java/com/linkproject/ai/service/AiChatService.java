package com.linkproject.ai.service;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.linkproject.ai.client.LlmClient;
import com.linkproject.ai.dto.LlmMessage;
import com.linkproject.ai.dto.LlmResponse;
import com.linkproject.ai.dto.LlmTool;
import com.linkproject.ai.entity.AiFeature;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * LLM 호출과 사용량 기록을 한 곳에서 한다. 자동 보강·새로고침·에이전트·브리핑은 LlmClient 대신 이 서비스로 LLM을 부른다.
 *
 * <ul>
 *   <li>호출할 때마다 ai_usage_log에 한 줄 기록한다. 에이전트처럼 한 요청에서 여러 번 부르면 그만큼 기록된다</li>
 *   <li>호출 한도 검사는 하지 않는다. 요청 시작 시 {@link AiUsageService#checkLimit}을 한 번 부른다</li>
 *   <li>기록이 실패해도 LLM 답변은 그대로 돌려준다 (사용량 기록 때문에 링크 저장 등이 실패하지 않게)</li>
 *   <li>LLM 호출 실패(LLM_UNAVAILABLE)는 그대로 던지고, 실패한 호출은 기록하지 않는다</li>
 *   <li>회원 요청은 {@link #chat}, 매일 브리핑 스케줄러처럼 회원 없이 도는 호출은 {@link #chatWithoutMember}.
 *   chat에 memberId null을 넘기면 LLM을 부르기 전에 401 UNAUTHORIZED로 막는다</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiChatService {

	/** 회원 없이 호출해도 되는 기능. 스케줄러로 도는 AI 기능이 늘면 여기에 추가한다. */
	static final Set<AiFeature> FEATURES_WITHOUT_MEMBER = EnumSet.of(AiFeature.BRIEFING);

	private final LlmClient llmClient;
	private final AiUsageService aiUsageService;

	/**
	 * 회원 요청으로 LLM을 부른다.
	 *
	 * @param memberId 요청한 회원. null이면 401 UNAUTHORIZED (BusinessException)
	 */
	public LlmResponse chat(Long memberId, AiFeature feature, List<LlmMessage> messages, List<LlmTool> tools) {
		AiUsageService.requireMember(memberId);
		return callAndRecord(memberId, feature, messages, tools);
	}

	/** Tool 없이 답변만 받는다 (요약 등). */
	public LlmResponse chat(Long memberId, AiFeature feature, List<LlmMessage> messages) {
		return chat(memberId, feature, messages, List.of());
	}

	/**
	 * 회원 없이 도는 호출. 사용량은 member_id 없이 기록되고 회원별 한도에 세지 않는다 (ERD ai_usage_log).
	 *
	 * <p>지금 회원 없이 도는 정당한 호출은 매일 브리핑 스케줄러(#47)뿐이라 {@link #FEATURES_WITHOUT_MEMBER}만 허용한다.
	 * 에이전트·새로고침처럼 회원이 시작하는 기능을 넘기면 코드 실수이므로 IllegalArgumentException.
	 */
	public LlmResponse chatWithoutMember(AiFeature feature, List<LlmMessage> messages) {
		if (!FEATURES_WITHOUT_MEMBER.contains(feature)) {
			throw new IllegalArgumentException("회원 없이 호출할 수 없는 기능입니다: " + feature);
		}
		return callAndRecord(null, feature, messages, List.of());
	}

	private LlmResponse callAndRecord(Long memberId, AiFeature feature, List<LlmMessage> messages,
			List<LlmTool> tools) {
		LlmResponse response = llmClient.chat(messages, tools);
		try {
			aiUsageService.record(memberId, feature, response.usage());
		} catch (RuntimeException exception) {
			log.warn("AI 사용량 기록 실패: memberId={}, feature={}", memberId, feature, exception);
		}
		return response;
	}
}
