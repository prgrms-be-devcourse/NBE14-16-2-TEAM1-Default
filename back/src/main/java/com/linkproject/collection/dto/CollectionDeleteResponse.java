package com.linkproject.collection.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** 서랍 삭제 결과 (COL-05). */
public record CollectionDeleteResponse(
		@Schema(description = "삭제한 서랍 ID", example = "3")
		Long deletedCollectionId,

		@Schema(description = "휴지통이나 미분류로 옮긴 링크 수. 이미 휴지통에 있던 링크는 세지 않는다", example = "12")
		int linkCount
) {
}
