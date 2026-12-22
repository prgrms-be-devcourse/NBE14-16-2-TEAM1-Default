package com.linkproject.auth.entity;

import java.time.Duration;
import java.time.LocalDateTime;

import com.linkproject.global.entity.BaseCreatedTimeEntity;
import com.linkproject.member.entity.Member;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Refresh Token. 컬럼과 제약은 ERD v3.2 refresh_token을 따른다. 로그인한 기기(브라우저)마다 유효한 행이 하나씩 있다.
 *
 * <ul>
 *   <li>토큰 원문은 저장하지 않고 SHA-256 해시만 저장한다</li>
 *   <li>재발급하면 행을 지우지 않고 revoked_at을 기록한다. 그 토큰이 다시 오면 탈취로 본다 (D-12)</li>
 * </ul>
 */
@Entity
@Table(
	name = "refresh_token",
	uniqueConstraints = @UniqueConstraint(name = "uk_refresh_token_hash", columnNames = "token_hash"),
	indexes = @Index(name = "idx_refresh_token_member", columnList = "member_id")
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RefreshToken extends BaseCreatedTimeEntity {

	public static final Duration VALIDITY = Duration.ofDays(7);

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "member_id", nullable = false, foreignKey = @ForeignKey(name = "fk_refresh_token_member"))
	private Member member;

	@Column(name = "token_hash", nullable = false, length = 64)
	private String tokenHash;

	@Column(name = "expires_at", nullable = false)
	private LocalDateTime expiresAt;

	/** 폐기 시각. null이면 아직 쓰지 않은 토큰이다. */
	@Column(name = "revoked_at")
	private LocalDateTime revokedAt;

	private RefreshToken(Member member, String tokenHash, LocalDateTime expiresAt) {
		this.member = member;
		this.tokenHash = tokenHash;
		this.expiresAt = expiresAt;
	}

	/** 발급 시각부터 7일 동안 쓸 수 있는 토큰을 만든다. */
	public static RefreshToken issue(Member member, String tokenHash, LocalDateTime issuedAt) {
		return new RefreshToken(member, tokenHash, issuedAt.plus(VALIDITY));
	}

	public boolean isExpired(LocalDateTime now) {
		return !now.isBefore(expiresAt);
	}
}
