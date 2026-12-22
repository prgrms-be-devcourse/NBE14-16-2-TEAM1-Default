package com.linkproject.link.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.linkproject.link.entity.EnrichStatus;
import com.linkproject.link.entity.Link;

/**
 * 링크 응답 객체 (API 명세 2-2). 링크 추가·상세 조회·수정 응답에 쓴다.
 */
public record LinkDetailResponse(
	Long linkId,
	String url,
	String title,
	String memo,
	Long collectionId,
	String collectionName,
	boolean favorite,
	boolean read,
	LocalDateTime readAt,
	LocalDate dueDate,
	boolean overdue,
	String summary,
	EnrichStatus enrichStatus,
	String enrichError,
	String suggestedCollectionName,
	LocalDateTime createdAt,
	LocalDateTime updatedAt
) {

	public static LinkDetailResponse from(Link link, LocalDate today) {
		LocalDate dueDate = link.getDueDate();
		return new LinkDetailResponse(
			link.getId(),
			link.getUrl(),
			link.getTitle(),
			link.getMemo(),
			link.getCollectionId(),
			link.getCollection().getName(),
			link.isFavorite(),
			link.isRead(),
			link.getReadAt(),
			dueDate,
			dueDate != null && dueDate.isBefore(today),
			link.getSummary(),
			link.getEnrichStatus(),
			link.getEnrichError(),
			link.getSuggestedCollectionName(),
			link.getCreatedAt(),
			link.getUpdatedAt()
		);
	}
}
