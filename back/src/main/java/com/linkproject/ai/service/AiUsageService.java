package com.linkproject.ai.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.ai.dto.LlmUsage;
import com.linkproject.ai.entity.AiFeature;
import com.linkproject.ai.entity.AiUsageLog;
import com.linkproject.ai.exception.AiErrorCode;
import com.linkproject.ai.policy.AiRateLimit;
import com.linkproject.ai.repository.AiUsageLogRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.global.error.CommonErrorCode;

/**
 * AI 사용량 기록과 호출 한도 (F-BASE-03, D-23).
 *
 * <p>한도는 ai_usage_log에 쌓인 기록 수로 센다. 사용 순서:
 * <pre>{@code
 * aiUsageService.checkLimit(memberId, AiFeature.REFRESH);   // 사용자 요청 시작 시 한 번
 * aiChatService.chat(memberId, AiFeature.REFRESH, messages); // LLM 호출 + 사용량 기록
 * }</pre>
 * 한계: 동시에 들어온 요청은 서로의 기록을 보기 전에 검사를 통과할 수 있어 한도를 조금 넘을 수 있다.
 */
@Service
@Transactional(readOnly = true)
public class AiUsageService {

	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

	private final AiUsageLogRepository aiUsageLogRepository;
	private final Clock clock;

	@Autowired
	public AiUsageService(AiUsageLogRepository aiUsageLogRepository) {
		this(aiUsageLogRepository, Clock.system(SEOUL));
	}

	/** 테스트에서 시각을 고정하려고 둔 생성자. */
	AiUsageService(AiUsageLogRepository aiUsageLogRepository, Clock clock) {
		this.aiUsageLogRepository = aiUsageLogRepository;
		this.clock = clock;
	}

	/**
	 * 회원이 그 기능의 한도를 다 썼으면 429 AI_RATE_LIMITED. 한도가 없는 기능은 통과.
	 * 한도는 회원 요청에만 걸므로 memberId가 null이면 401 UNAUTHORIZED (비회원 요청이 한도 없이 LLM을 부르지 못하게 한다).
	 */
	public void checkLimit(Long memberId, AiFeature feature) {
		requireMember(memberId);
		LocalDateTime now = now();
		for (AiRateLimit limit : AiRateLimit.of(feature)) {
			long used = aiUsageLogRepository.countByMemberIdAndFeatureAndCreatedAtGreaterThanEqual(
					memberId, feature, limit.windowStart(now));
			if (used >= limit.getMaxCalls()) {
				throw new BusinessException(AiErrorCode.AI_RATE_LIMITED);
			}
		}
	}

	/**
	 * LLM 호출 한 번의 사용량을 기록한다. 호출한 쪽의 트랜잭션이 롤백돼도 LLM 비용은 이미 쓴 것이라 따로 커밋한다.
	 */
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void record(Long memberId, AiFeature feature, LlmUsage usage) {
		aiUsageLogRepository.save(AiUsageLog.of(memberId, feature, usage, now()));
	}

	/**
	 * 로그인한 회원의 요청인지 확인한다. 로그인 필터(#12)가 먼저 막지만, 필터가 없거나 컨트롤러가 회원 정보를 빠뜨려도
	 * 비회원 요청은 LLM을 부르기 전에 "로그인이 필요합니다."(401)로 끝난다.
	 */
	static void requireMember(Long memberId) {
		if (memberId == null) {
			throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
		}
	}

	private LocalDateTime now() {
		return LocalDateTime.now(clock);
	}
}
