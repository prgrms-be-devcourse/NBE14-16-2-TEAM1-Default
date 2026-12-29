package com.linkproject.collection.dto;

import com.linkproject.collection.entity.Collection;
import com.linkproject.global.entity.Color;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

/**
 * 서랍 수정 요청 (COL-04·COL-07). 보낸 값만 바꾸고, 보내지 않은(null) 값은 그대로 둔다. 이름 규칙은 서랍 만들기와 같다.
 *
 * @param name  새 이름. 보냈다면 빈 값일 수 없다
 * @param color 새 색상
 */
public record CollectionUpdateRequest(
		@Schema(description = "새 이름. 규칙은 서랍 만들기와 같다. 보내지 않으면 그대로 둔다", example = "백엔드 공부", nullable = true,
				minLength = 1, maxLength = Collection.NAME_MAX_LENGTH)
		@Size(min = 1, message = "서랍 이름을 입력해 주세요.")
		@Size(max = Collection.NAME_MAX_LENGTH, message = "서랍 이름은 최대 20자입니다.")
		String name,

		@Schema(description = "새 색상. 보내지 않으면 그대로 둔다", example = "GREEN", nullable = true)
		Color color
) {

	public CollectionUpdateRequest {
		name = name == null ? null : name.strip();
	}
}
