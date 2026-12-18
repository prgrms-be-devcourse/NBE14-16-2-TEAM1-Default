package com.linkproject.global.response;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import com.linkproject.global.error.CommonErrorCode;

import tools.jackson.databind.json.JsonMapper;

/** 팀 API 명세 "1-1. 공통 응답 형식", "1-2. 페이지 응답 형식"대로 JSON이 나오는지 확인한다. */
class ApiResponseTest {

	private final JsonMapper jsonMapper = JsonMapper.builder().build();

	@Test
	void 성공_응답은_code_200_message_null() {
		String json = jsonMapper.writeValueAsString(ApiResponse.ok(Map.of("linkId", 10)));

		assertThat(json).isEqualTo("{\"code\":200,\"message\":null,\"content\":{\"linkId\":10}}");
	}

	@Test
	void 내용_없는_성공_응답도_content_키를_null로_포함한다() {
		String json = jsonMapper.writeValueAsString(ApiResponse.ok());

		assertThat(json).isEqualTo("{\"code\":200,\"message\":null,\"content\":null}");
	}

	@Test
	void 실패_응답은_5자리_에러코드와_메시지_content_null() {
		String json = jsonMapper.writeValueAsString(ApiResponse.fail(CommonErrorCode.NOT_FOUND));

		assertThat(json).isEqualTo("{\"code\":40400,\"message\":\"요청한 주소를 찾을 수 없습니다.\",\"content\":null}");
	}

	@Test
	void 실패_응답에_content를_담을_수_있다() {
		var fieldErrors = Map.of("fieldErrors", List.of(Map.of("field", "url", "reason", "필수입니다.")));

		String json = jsonMapper.writeValueAsString(ApiResponse.fail(CommonErrorCode.INVALID_INPUT, fieldErrors));

		assertThat(json).contains("\"code\":40000", "\"fieldErrors\"", "\"field\":\"url\"");
	}

	@Test
	void 페이지_응답은_items와_페이지_정보를_담는다() {
		var page = new PageImpl<>(List.of(1, 2), PageRequest.of(0, 2), 5);

		String json = jsonMapper.writeValueAsString(PageResponse.from(page, n -> n * 10));

		assertThat(json).isEqualTo(
				"{\"items\":[10,20],\"page\":0,\"size\":2,\"totalElements\":5,\"totalPages\":3,\"hasNext\":true}");
	}
}
