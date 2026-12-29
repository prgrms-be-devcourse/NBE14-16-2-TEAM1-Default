package com.linkproject.link.dto;

import java.time.LocalDateTime;

import com.linkproject.link.entity.Link;

/** 휴지통의 링크 (TRASH-02). autoDeleteAt은 자동으로 영구 삭제되는 시각이다. */
public record TrashLinkResponse(
	Long linkId,
	String title,
	String url,
	Long collectionId,
	String collectionName,
	LocalDateTime deletedAt,
	LocalDateTime autoDeleteAt
) {

	public static TrashLinkResponse from(Link link) {
		return new TrashLinkResponse(
			link.getId(),
			link.getTitle(),
			link.getUrl(),
			link.getCollectionId(),
			link.getCollection().getName(),
			link.getDeletedAt(),
			link.getDeletedAt().plusDays(Link.TRASH_RETENTION_DAYS)
		);
	}
}
