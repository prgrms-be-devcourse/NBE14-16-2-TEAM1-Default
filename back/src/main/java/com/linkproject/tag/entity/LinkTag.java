package com.linkproject.tag.entity;

import java.io.Serializable;

import org.springframework.data.domain.Persistable;

import com.linkproject.global.entity.BaseCreatedTimeEntity;
import com.linkproject.link.entity.Link;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 링크와 태그의 연결 (ERD link_tag 테이블). 기본 키가 (link_id, tag_id)라 같은 태그를 한 링크에 두 번 붙일 수 없다.
 * 붙이고 떼는 일은 LinkTagService가 한다.
 */
@Entity
@Table(name = "link_tag", indexes = @Index(name = "idx_link_tag_tag", columnList = "tag_id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LinkTag extends BaseCreatedTimeEntity implements Persistable<LinkTag.Id> {

	@EmbeddedId
	private Id id;

	@MapsId("linkId")
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "link_id", nullable = false, foreignKey = @ForeignKey(name = "fk_link_tag_link"))
	private Link link;

	@MapsId("tagId")
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "tag_id", nullable = false, foreignKey = @ForeignKey(name = "fk_link_tag_tag"))
	private Tag tag;

	private LinkTag(Link link, Tag tag) {
		this.id = new Id(link.getId(), tag.getId());
		this.link = link;
		this.tag = tag;
	}

	/** 저장된 링크에 저장된 태그를 붙인다. */
	public static LinkTag create(Link link, Tag tag) {
		return new LinkTag(link, tag);
	}

	/** 기본 키를 직접 정하므로, 저장할 때 이미 있는 행인지 조회하지 않게 새 행인지 알려 준다. */
	@Override
	public boolean isNew() {
		return getCreatedAt() == null;
	}

	/** 기본 키 (link_id, tag_id). */
	@Embeddable
	public record Id(
		@Column(name = "link_id") Long linkId,
		@Column(name = "tag_id") Long tagId
	) implements Serializable {
	}
}
