package com.linkproject.collection.dto;

import java.time.LocalDateTime;

import com.linkproject.collection.entity.Collection;
import com.linkproject.global.entity.Color;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 서랍 상세. 서랍 생성(COL-01)·상세(COL-03)·수정(COL-04) 응답에 쓴다.
 *
 * @param linkCount 서랍 안의 링크 수. 휴지통의 링크는 세지 않는다
 */
public record CollectionDetailResponse(
		@Schema(description = "서랍 ID", example = "3")
		Long collectionId,

		@Schema(description = "서랍 이름", example = "개발 공부")
		String name,

		@Schema(description = "색상", example = "BLUE")
		Color color,

		@Schema(description = "기본 서랍(미분류) 여부", example = "false")
		boolean isDefault,

		@Schema(description = "서랍 안의 링크 수. 휴지통의 링크는 세지 않는다. 새 서랍은 0", example = "0")
		long linkCount,

		@Schema(description = "만든 시각")
		LocalDateTime createdAt
) {

	public static CollectionDetailResponse from(Collection collection, long linkCount) {
		return new CollectionDetailResponse(collection.getId(), collection.getName(), collection.getColor(),
				collection.isDefault(), linkCount, collection.getCreatedAt());
	}
}
