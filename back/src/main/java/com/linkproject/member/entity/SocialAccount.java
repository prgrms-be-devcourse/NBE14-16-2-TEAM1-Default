package com.linkproject.member.entity;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.linkproject.global.entity.BaseCreatedTimeEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 소셜 계정. 컬럼과 제약은 ERD social_account를 따른다. 이 행이 있는 회원이 소셜 로그인 회원이다.
 *
 * <p>이메일은 소셜 서비스에서 바뀔 수 있으므로, 같은 사람인지는 소셜 서비스의 회원 번호로 확인한다.
 */
@Entity
@Table(
	name = "social_account",
	uniqueConstraints = {
		@UniqueConstraint(name = "uk_social_account_provider_user", columnNames = {"provider", "provider_user_id"}),
		@UniqueConstraint(name = "uk_social_account_member", columnNames = "member_id")
	}
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SocialAccount extends BaseCreatedTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "member_id", nullable = false, foreignKey = @ForeignKey(name = "fk_social_account_member"))
	private Member member;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(nullable = false, length = 10)
	private SocialProvider provider;

	/** 소셜 서비스의 회원 번호. */
	@Column(name = "provider_user_id", nullable = false, length = 100)
	private String providerUserId;

	private SocialAccount(Member member, SocialProvider provider, String providerUserId) {
		this.member = member;
		this.provider = provider;
		this.providerUserId = providerUserId;
	}

	public static SocialAccount create(Member member, SocialProvider provider, String providerUserId) {
		return new SocialAccount(member, provider, providerUserId);
	}
}
