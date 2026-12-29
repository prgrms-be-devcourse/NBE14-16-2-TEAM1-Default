package com.linkproject.link.dto;

import com.linkproject.link.entity.Link;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 링크 수정 요청 (LINK-04, PATCH /api/links/{linkId}). 보낸 값만 바꾸고, 보내지 않은(null) 값은 그대로 둔다.
 *
 * <p>입력 규칙은 링크 추가와 같다 (D-05).
 *
 * @param url 보냈다면 빈 값일 수 없다. 바뀌면 페이지 제목을 다시 가져온다
 * @param title 빈 값으로 보내면 URL이 제목이 된다
 * @param memo 빈 값으로 보내면 메모를 지운다
 * @param collectionId 옮길 서랍 (LINK-06). 지금 서랍과 같으면 그대로 둔다
 */
public record LinkUpdateRequest(
	@Pattern(regexp = "(?s).*\\S.*", message = "URL을 입력해 주세요.")
	@Size(max = Link.URL_MAX_LENGTH, message = "URL은 최대 2,048자입니다.")
	String url,

	@Size(max = Link.TITLE_MAX_LENGTH, message = "제목은 최대 100자입니다.")
	String title,

	@Size(max = Link.MEMO_MAX_LENGTH, message = "메모는 최대 500자입니다.")
	String memo,

	Long collectionId
) {
}
