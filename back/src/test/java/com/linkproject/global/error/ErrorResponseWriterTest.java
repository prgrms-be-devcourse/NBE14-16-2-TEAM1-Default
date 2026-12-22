package com.linkproject.global.error;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletResponse;

@SpringBootTest
class ErrorResponseWriterTest {

	@Autowired
	private ErrorResponseWriter errorResponseWriter;

	@Test
	void 에러_코드를_팀_응답_형식의_JSON으로_쓴다() throws Exception {
		MockHttpServletResponse response = new MockHttpServletResponse();

		errorResponseWriter.write(response, CommonErrorCode.TOKEN_EXPIRED);

		assertThat(response.getStatus()).isEqualTo(401);
		assertThat(response.getContentType()).startsWith("application/json");
		assertThat(response.getCharacterEncoding()).isEqualTo("UTF-8");
		assertThat(response.getContentAsString())
			.isEqualTo("{\"code\":40101,\"message\":\"토큰이 만료되었습니다.\",\"content\":null}");
	}
}
