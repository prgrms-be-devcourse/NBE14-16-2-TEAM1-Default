package com.linkproject.ai.repository;

import java.time.LocalDateTime;

import org.springframework.data.jpa.repository.JpaRepository;

import com.linkproject.ai.entity.AiFeature;
import com.linkproject.ai.entity.AiUsageLog;

public interface AiUsageLogRepository extends JpaRepository<AiUsageLog, Long> {

	/** 회원이 from 이후 그 기능으로 LLM을 호출한 횟수. INDEX(member_id, created_at)를 탄다. */
	long countByMemberIdAndFeatureAndCreatedAtGreaterThanEqual(Long memberId, AiFeature feature,
			LocalDateTime from);
}
