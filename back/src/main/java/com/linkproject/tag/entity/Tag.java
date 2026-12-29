package com.linkproject.tag.entity;

import java.util.Locale;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.linkproject.global.entity.BaseTimeEntity;
import com.linkproject.global.entity.Color;
import com.linkproject.member.entity.Member;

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
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 회원이 링크를 분류하려고 만든 태그 (ERD tag 테이블). 모든 서랍에서 함께 쓴다.
 *
 * <p>UNIQUE (member_id, name_key): 내 태그끼리 대소문자만 다른 이름도 중복으로 본다. 다른 회원과는 같은 이름을 쓸 수 있다.
 */
@Entity
@Table(name = "tag", uniqueConstraints =
	@UniqueConstraint(name = Tag.UK_MEMBER_NAME_KEY, columnNames = {"member_id", "name_key"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Tag extends BaseTimeEntity {

	public static final int NAME_MAX_LENGTH = 20;
	/** 회원 한 명이 가질 수 있는 태그 수. */
	public static final int MAX_PER_MEMBER = 50;
	/** 링크 하나에 붙일 수 있는 태그 수. */
	public static final int MAX_PER_LINK = 10;
	/** 회원·이름 유니크 제약 이름. 저장 중 이 제약에 걸렸는지 구분할 때 쓴다. */
	public static final String UK_MEMBER_NAME_KEY = "uk_tag_member_name_key";

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "member_id", nullable = false, foreignKey = @ForeignKey(name = "fk_tag_member"))
	private Member member;

	/** 회원이 입력한 이름. 화면에는 이 값을 보여 준다. */
	@Column(name = "name", nullable = false, length = NAME_MAX_LENGTH)
	private String name;

	/** 소문자로 바꾼 이름. 중복 검사와 이름순 정렬에 쓴다. */
	@Column(name = "name_key", nullable = false, length = NAME_MAX_LENGTH)
	private String nameKey;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "color", nullable = false, length = 10)
	private Color color;

	private Tag(Member member, String name, Color color) {
		this.member = member;
		this.name = name.strip();
		this.nameKey = toNameKey(name);
		this.color = color;
	}

	/** 새 태그를 만든다. 이름은 앞뒤 공백을 지우고 저장한다. */
	public static Tag create(Member member, String name, Color color) {
		return new Tag(member, name, color);
	}

	/** 이름을 바꾼다. 앞뒤 공백을 지우고, 비교용 이름도 함께 바꾼다 (TAG-03). */
	public void rename(String newName) {
		this.name = newName.strip();
		this.nameKey = toNameKey(newName);
	}

	/** 색상을 바꾼다 (TAG-03). */
	public void changeColor(Color newColor) {
		this.color = newColor;
	}

	/** 이름을 비교할 때 쓰는 값. "Spring"과 "spring"은 같은 값이 된다. */
	public static String toNameKey(String name) {
		return name.strip().toLowerCase(Locale.ROOT);
	}
}
