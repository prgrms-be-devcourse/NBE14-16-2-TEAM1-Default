package com.linkproject.tag.dto;

import com.linkproject.global.entity.Color;
import com.linkproject.tag.entity.Tag;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 태그 만들기 요청 (TAG-01). 이름은 앞뒤 공백을 지운 뒤 검사한다.
 *
 * @param name  태그 이름. 앞뒤 공백 제거 후 1~20자, 대소문자를 구분하지 않고 중복 불가
 * @param color 색상. 없으면 GRAY
 */
public record TagCreateRequest(
	@Schema(description = "태그 이름. 앞뒤 공백 제거 후 1~20자. 한글·영문·숫자·키보드 특수기호·중간 공백", example = "Spring")
	@NotBlank(message = "태그 이름을 입력해 주세요.")
	@Size(max = Tag.NAME_MAX_LENGTH, message = "태그 이름은 최대 20자입니다.")
	@Pattern(regexp = NAME_PATTERN, message = "태그 이름은 한글, 영문, 숫자, 특수기호만 쓸 수 있습니다.")
	String name,

	@Schema(description = "색상. 보내지 않으면 GRAY", example = "GREEN", nullable = true)
	Color color
) {

	/**
	 * 한글("ㅋㅋ" 같은 자음·모음도 포함)·영문·숫자·키보드 특수기호 32종·공백.
	 * " -~"는 공백부터 ~까지로, 영문·숫자·특수기호·공백이 모두 들어 있다. Swagger에도 나오므로 프론트에서도 통하는 표현만 쓴다.
	 */
	private static final String NAME_PATTERN = "[ㄱ-ㅎㅏ-ㅣ가-힣 -~]*";

	public TagCreateRequest {
		name = name == null ? null : name.strip();
		color = color == null ? Color.GRAY : color;
	}
}
