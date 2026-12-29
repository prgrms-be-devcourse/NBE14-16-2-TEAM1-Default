package com.linkproject.link.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.linkproject.link.entity.Link;
import com.linkproject.link.entity.PreviewStatus;

/** 링크 상세 (API 명세 7장). 링크 객체에 읽은 시각을 더한다. 상세 조회·수정 응답에 쓴다. */
public record LinkDetailResponse(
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
	LocalDateTime readAt,
	LocalDateTime createdAt,
	LocalDateTime updatedAt
) {

	public static LinkDetailResponse from(Link link, List<LinkTagResponse> tags) {
		return new LinkDetailResponse(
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
			link.getReadAt(),
			link.getCreatedAt(),
			link.getUpdatedAt()
		);
	}
}
