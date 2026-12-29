package com.linkproject.link.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.linkproject.link.entity.Link;
import com.linkproject.link.entity.PreviewStatus;

/** 링크 객체 (API 명세 7장). 링크 추가와 모든 목록이 함께 쓴다. */
public record LinkSummary(
	Long linkId,
	Long collectionId,
	String collectionName,
	String url,
	String title,
	String memo,
	String description,
	String thumbnailUrl,
	PreviewStatus previewStatus,
	List<LinkTagResponse> tags,
	boolean read,
	boolean favorite,
	LocalDate remindDate,
	LocalDateTime createdAt,
	LocalDateTime updatedAt
) {

	public static LinkSummary from(Link link, List<LinkTagResponse> tags) {
		return new LinkSummary(
			link.getId(),
			link.getCollectionId(),
			link.getCollection().getName(),
			link.getUrl(),
			link.getTitle(),
			link.getMemo(),
			link.getDescription(),
			link.getThumbnailUrl(),
			link.getPreviewStatus(),
			tags,
			link.isRead(),
			link.isFavorite(),
			link.getRemindDate(),
			link.getCreatedAt(),
			link.getUpdatedAt()
		);
	}
}
