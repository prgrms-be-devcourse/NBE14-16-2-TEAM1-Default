package com.linkproject.link.dto;

import com.linkproject.link.entity.Link;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 링크 추가 요청 (LINK-01, POST /api/links).
 *
 * <p>http·https 형식 검사는 여기서 하지 않고, 서비스에서 UrlNormalizer가 실패하면 INVALID_URL(40030)로 응답한다.
 *
 * @param collectionId 비우면 미분류 서랍에 저장한다
 */
public record LinkCreateRequest(
	@NotBlank(message = "URL을 입력해 주세요.")
	@Size(max = Link.URL_MAX_LENGTH, message = "URL은 최대 2,048자입니다.")
	String url,

	@Size(max = Link.TITLE_MAX_LENGTH, message = "제목은 최대 100자입니다.")
	String title,

	@Size(max = Link.MEMO_MAX_LENGTH, message = "메모는 최대 500자입니다.")
	String memo,

	Long collectionId
) {
}
