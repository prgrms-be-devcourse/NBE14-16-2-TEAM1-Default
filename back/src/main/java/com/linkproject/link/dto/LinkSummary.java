package com.linkproject.link.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.linkproject.link.entity.EnrichStatus;
import com.linkproject.link.entity.Link;

/**
 * 링크 목록 항목 (API 명세 2-2 LinkSummary). 서랍 링크 목록·즐겨찾기·검색 목록이 함께 쓴다.
 *
 * @param overdue 마감일이 오늘보다 이전이면 true (LINK-13). 마감일이 없거나 오늘이면 false
 */
public record LinkSummary(
	Long linkId,
	String url,
	String title,
	String memo,
	String summary,
	EnrichStatus enrichStatus,
	Long collectionId,
	String collectionName,
	boolean read,
	boolean favorite,
	LocalDate dueDate,
	boolean overdue,
	LocalDateTime createdAt,
	LocalDateTime updatedAt
) {

	public static LinkSummary from(Link link, LocalDate today) {
		LocalDate dueDate = link.getDueDate();
		return new LinkSummary(
			link.getId(),
			link.getUrl(),
			link.getTitle(),
			link.getMemo(),
			link.getSummary(),
			link.getEnrichStatus(),
			link.getCollectionId(),
			link.getCollection().getName(),
			link.isRead(),
			link.isFavorite(),
			dueDate,
			dueDate != null && dueDate.isBefore(today),
			link.getCreatedAt(),
			link.getUpdatedAt()
		);
	}
}
