package com.linkproject.link.dto;

import java.util.List;

import com.linkproject.link.entity.Link;
import com.linkproject.tag.entity.Tag;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 링크 추가 요청 (LINK-01, POST /api/links).
 *
 * <p>http·https 형식 검사는 여기서 하지 않고, 서비스에서 UrlNormalizer가 실패하면 INVALID_URL(40030)로 응답한다.
 *
 * @param collectionId 비우면 미분류 서랍에 저장한다
 * @param tagIds 붙일 태그. 중복을 빼고 최대 10개, 비우면 태그 없이 저장한다
 */
public record LinkCreateRequest(
	@NotBlank(message = "URL을 입력해 주세요.")
	@Size(max = Link.URL_MAX_LENGTH, message = "URL은 최대 2,048자입니다.")
	String url,

	@Size(max = Link.TITLE_MAX_LENGTH, message = "제목은 최대 100자입니다.")
	String title,

	@Size(max = Link.MEMO_MAX_LENGTH, message = "메모는 최대 500자입니다.")
	String memo,

	Long collectionId,

	@Schema(description = "붙일 태그 ID. 중복을 빼고 최대 10개", example = "[3, 5]", nullable = true)
	@Size(max = Tag.MAX_PER_LINK, message = "태그는 최대 10개까지 붙일 수 있습니다.")
	List<@NotNull(message = "태그 ID를 입력해 주세요.") Long> tagIds
) {

	public LinkCreateRequest {
		tagIds = tagIds == null ? null : tagIds.stream().distinct().toList();
	}
}
