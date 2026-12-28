package com.linkproject.collection.dto;

import com.linkproject.collection.entity.Collection;
import com.linkproject.global.entity.Color;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 서랍 목록 항목 (COL-02). 링크 수와 만든 시각은 {@link CollectionDetailResponse}에서 준다.
 *
 * @param collectionId 서랍 ID
 * @param name         서랍 이름
 * @param color        색상
 * @param isDefault    기본 서랍("미분류")이면 true
 */
public record CollectionResponse(
		@Schema(description = "서랍 ID", example = "3")
		Long collectionId,

		@Schema(description = "서랍 이름", example = "개발 공부")
		String name,

		@Schema(description = "색상", example = "BLUE")
		Color color,

		@Schema(description = "기본 서랍(미분류) 여부", example = "false")
		boolean isDefault
) {

	public static CollectionResponse from(Collection collection) {
		return new CollectionResponse(collection.getId(), collection.getName(), collection.getColor(),
				collection.isDefault());
	}
}
