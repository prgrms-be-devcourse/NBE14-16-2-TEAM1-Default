package com.linkproject.ai.policy;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import com.linkproject.ai.entity.AiFeature;

/**
 * 기능별 AI 호출 한도 (기능 명세 D-23). 회원 기준이며 넘으면 429 AI_RATE_LIMITED.
 *
 * <ul>
 *   <li>분 단위: 지금부터 1분 전까지 (계속 움직이는 창)</li>
 *   <li>하루 단위: 한국 시간 오늘 0시부터 (자정에 초기화)</li>
 * </ul>
 * 자동 보강(ENRICH)은 링크를 저장할 때마다 실행되므로 한도가 없다.
 */
public enum AiRateLimit {

	AGENT_PER_MINUTE(AiFeature.AGENT, 10, Window.MINUTE),
	AGENT_PER_DAY(AiFeature.AGENT, 100, Window.DAY),
	REFRESH_PER_MINUTE(AiFeature.REFRESH, 5, Window.MINUTE),
	BRIEFING_PER_DAY(AiFeature.BRIEFING, 3, Window.DAY);

	private final AiFeature feature;
	private final int maxCalls;
	private final Window window;

	AiRateLimit(AiFeature feature, int maxCalls, Window window) {
		this.feature = feature;
		this.maxCalls = maxCalls;
		this.window = window;
	}

	/** 그 기능에 걸린 한도들. 없으면 빈 목록. */
	public static List<AiRateLimit> of(AiFeature feature) {
		return Arrays.stream(values()).filter(limit -> limit.feature == feature).toList();
	}

	public int getMaxCalls() {
		return maxCalls;
	}

	/** now 기준으로 횟수를 셀 시작 시각. */
	public LocalDateTime windowStart(LocalDateTime now) {
		return window == Window.MINUTE ? now.minusMinutes(1) : now.toLocalDate().atStartOfDay();
	}

	private enum Window {
		MINUTE,
		DAY
	}
}
