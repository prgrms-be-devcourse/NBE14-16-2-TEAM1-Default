package com.linkproject.ai.entity;

import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.linkproject.ai.dto.LlmUsage;
import com.linkproject.member.entity.Member;

import jakarta.persistence.Column;
import jakarta.persistence.ConstraintMode;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * LLM 호출 한 번의 토큰 사용량 (ERD ai_usage_log).
 *
 * <ul>
 *   <li>member_id는 NULL 허용: 회원 탈퇴 시 null로 바꾸고(#31), 회원 없이 도는 호출도 null</li>
 *   <li>created_at만 있다 (수정하지 않는 기록). 호출 한도 계산과 같은 시계를 쓰도록 서비스가 시각을 넣는다</li>
 *   <li>INDEX(member_id, created_at)는 회원별 호출 한도 확인(D-23), INDEX(created_at)는 일별 집계(F-ADM-04)</li>
 * </ul>
 *
 * <p>회원은 ID로 저장한다. 다른 도메인 Repository로 Member를 조회하지 않으려고, 연관관계는 외래 키를 만들기 위해 읽기 전용으로만 둔다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "ai_usage_log", indexes = {
	@Index(name = "idx_ai_usage_log_member_created", columnList = "member_id, created_at"),
	@Index(name = "idx_ai_usage_log_created", columnList = "created_at")
})
public class AiUsageLog {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "member_id")
	private Long memberId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", insertable = false, updatable = false,
			foreignKey = @ForeignKey(name = "fk_ai_usage_log_member", value = ConstraintMode.CONSTRAINT))
	private Member member;

	// Hibernate 7은 enum을 DB enum 타입으로 만든다. ERD대로 VARCHAR로 저장해 값을 추가해도 테이블을 바꾸지 않게 한다
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(nullable = false, length = 10)
	private AiFeature feature;

	@Column(name = "prompt_tokens", nullable = false)
	private int promptTokens;

	@Column(name = "completion_tokens", nullable = false)
	private int completionTokens;

	@Column(name = "created_at", nullable = false, updatable = false)
	private LocalDateTime createdAt;

	private AiUsageLog(Long memberId, AiFeature feature, int promptTokens, int completionTokens,
			LocalDateTime createdAt) {
		this.memberId = memberId;
		this.feature = feature;
		this.promptTokens = promptTokens;
		this.completionTokens = completionTokens;
		this.createdAt = createdAt;
	}

	public static AiUsageLog of(Long memberId, AiFeature feature, LlmUsage usage, LocalDateTime createdAt) {
		return new AiUsageLog(memberId, feature, usage.promptTokens(), usage.completionTokens(), createdAt);
	}
}
