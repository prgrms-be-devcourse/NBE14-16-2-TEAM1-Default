package com.linkproject.collection.dto;

import com.linkproject.collection.entity.Collection;
import com.linkproject.global.entity.Color;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 서랍 생성 요청 (COL-01, POST /api/collections).
 *
 * <p>이름은 앞뒤 공백을 지운 뒤 검사한다 (D-17). 그래서 "  개발  "은 "개발"로 저장되고, 공백만 있으면 비어 있는 이름이다.
 *
 * @param name  서랍 이름. 앞뒤 공백 제거 후 1~20자, 대소문자 구분
 * @param color 색상. 없으면 GRAY
 */
public record CollectionCreateRequest(
		@Schema(description = "서랍 이름. 앞뒤 공백 제거 후 1~20자", example = "개발 공부")
		@NotBlank(message = "서랍 이름을 입력해 주세요.")
		@Size(max = Collection.NAME_MAX_LENGTH, message = "서랍 이름은 최대 20자입니다.")
		String name,

		@Schema(description = "색상. 보내지 않으면 GRAY", example = "BLUE", nullable = true)
		Color color
) {

	public CollectionCreateRequest {
		name = name == null ? null : name.strip();
		color = color == null ? Color.GRAY : color;
	}
}
