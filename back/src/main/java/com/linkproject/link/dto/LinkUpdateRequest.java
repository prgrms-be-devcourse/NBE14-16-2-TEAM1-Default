package com.linkproject.link.dto;

import java.util.List;

import com.linkproject.link.entity.Link;
import com.linkproject.tag.entity.Tag;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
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
 * @param tagIds 보낸 목록으로 교체한다. 빈 목록이면 모두 뗀다. 중복을 빼고 최대 10개
 * @param favorite 즐겨찾기 지정·해제 (LINK-09). 이미 같은 상태여도 성공한다
 */
public record LinkUpdateRequest(
	@Pattern(regexp = "(?s).*\\S.*", message = "URL을 입력해 주세요.")
	@Size(max = Link.URL_MAX_LENGTH, message = "URL은 최대 2,048자입니다.")
	String url,

	@Size(max = Link.TITLE_MAX_LENGTH, message = "제목은 최대 100자입니다.")
	String title,

	@Size(max = Link.MEMO_MAX_LENGTH, message = "메모는 최대 500자입니다.")
	String memo,

	Long collectionId,

	@Schema(description = "태그 ID. 보낸 목록으로 교체하고 []이면 모두 뗀다. 중복을 빼고 최대 10개", example = "[3, 5]", nullable = true)
	@Size(max = Tag.MAX_PER_LINK, message = "태그는 최대 10개까지 붙일 수 있습니다.")
	List<@NotNull(message = "태그 ID를 입력해 주세요.") Long> tagIds,

	@Schema(description = "즐겨찾기 지정·해제. 이미 같은 상태여도 성공한다", example = "true", nullable = true)
	Boolean favorite
) {

	public LinkUpdateRequest {
		tagIds = tagIds == null ? null : tagIds.stream().distinct().toList();
	}
}
