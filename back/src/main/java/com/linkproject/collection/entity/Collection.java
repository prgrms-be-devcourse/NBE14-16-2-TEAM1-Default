package com.linkproject.collection.entity;

import com.linkproject.global.entity.BaseTimeEntity;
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
 * 서랍(저장소). ERD collection 테이블.
 *
 * <ul>
 *   <li>UNIQUE (member_id, name): 미분류 서랍을 포함해 내 서랍끼리 이름 중복 불가. 다른 회원과는 같은 이름 허용</li>
 *   <li>회원마다 isDefault=true인 서랍은 정확히 하나. DB 제약이 아니라 서비스 로직으로 보장한다</li>
 *   <li>기본 서랍은 이름이 아니라 isDefault로 구분한다. 이름은 바꿀 수 있다 (D-16)</li>
 * </ul>
 */
@Entity
@Table(
		name = "collection",
		uniqueConstraints = @UniqueConstraint(name = Collection.UK_MEMBER_NAME, columnNames = {"member_id", "name"}),
		indexes = @Index(name = "idx_collection_member_created", columnList = "member_id, created_at")
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Collection extends BaseTimeEntity {

	public static final String DEFAULT_NAME = "미분류";
	public static final int NAME_MAX_LENGTH = 20;
	/** 회원·이름 유니크 제약 이름. 저장 중 이 제약에 걸렸는지 구분할 때 쓴다. */
	public static final String UK_MEMBER_NAME = "uk_collection_member_name";

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "member_id", nullable = false, foreignKey = @ForeignKey(name = "fk_collection_member"))
	private Member member;

	@Column(name = "name", nullable = false, length = NAME_MAX_LENGTH)
	private String name;

	@Column(name = "is_default", nullable = false)
	private boolean isDefault;

	private Collection(Member member, String name, boolean isDefault) {
		this.member = member;
		this.name = name.strip();
		this.isDefault = isDefault;
	}

	/** 사용자가 만드는 일반 서랍. 이름은 앞뒤 공백을 제거해 저장한다 (D-17). */
	public static Collection create(Member member, String name) {
		return new Collection(member, name, false);
	}

	/** 가입할 때 회원마다 하나 만드는 기본 서랍 "미분류". */
	public static Collection createDefault(Member member) {
		return new Collection(member, DEFAULT_NAME, true);
	}

	/** 회원 ID. member는 지연 로딩이지만 ID만 꺼낼 때는 회원을 조회하지 않는다. */
	public Long getMemberId() {
		return member.getId();
	}
}
