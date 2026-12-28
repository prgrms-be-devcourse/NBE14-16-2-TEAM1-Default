package com.linkproject.tag.dto;

import com.linkproject.global.entity.Color;
import com.linkproject.tag.entity.Tag;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 태그 (API 명세 8장). 태그 생성(TAG-01)·수정(TAG-03) 응답과 목록(TAG-04) 항목에 쓴다.
 *
 * @param linkCount 이 태그가 붙은 링크 수. 휴지통에 있는 링크는 뺀다
 */
public record TagResponse(
	@Schema(description = "태그 ID", example = "3")
	Long tagId,

	@Schema(description = "태그 이름", example = "Spring")
	String name,

	@Schema(description = "색상", example = "GREEN")
	Color color,

	@Schema(description = "이 태그가 붙은 링크 수(휴지통 제외). 새 태그는 0", example = "7")
	long linkCount
) {

	public static TagResponse from(Tag tag, long linkCount) {
		return new TagResponse(tag.getId(), tag.getName(), tag.getColor(), linkCount);
	}
}
