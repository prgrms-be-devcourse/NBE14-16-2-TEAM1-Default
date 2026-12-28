package com.linkproject.tag.dto;

import com.linkproject.global.entity.Color;
import com.linkproject.tag.entity.Tag;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 태그 수정 요청 (TAG-03). 보낸 값만 바꾸고, 보내지 않은(null) 값은 그대로 둔다. 이름 규칙은 태그 만들기와 같다.
 *
 * @param name  새 이름. 보냈다면 빈 값일 수 없다
 * @param color 새 색상
 */
public record TagUpdateRequest(
	@Schema(description = "새 이름. 규칙은 태그 만들기와 같다. 보내지 않으면 그대로 둔다", example = "Spring Boot", nullable = true,
		minLength = 1, maxLength = Tag.NAME_MAX_LENGTH)
	@Size(min = 1, message = "태그 이름을 입력해 주세요.")
	@Size(max = Tag.NAME_MAX_LENGTH, message = "태그 이름은 최대 20자입니다.")
	@Pattern(regexp = TagCreateRequest.NAME_PATTERN, message = "태그 이름은 한글, 영문, 숫자, 특수기호만 쓸 수 있습니다.")
	String name,

	@Schema(description = "새 색상. 보내지 않으면 그대로 둔다", example = "BLUE", nullable = true)
	Color color
) {

	public TagUpdateRequest {
		name = name == null ? null : name.strip();
	}
}
