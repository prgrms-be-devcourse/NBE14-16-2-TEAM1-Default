package com.linkproject.global.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = "cors.allowed-origins=http://localhost:3000, https://linkdrawer.example")
@AutoConfigureMockMvc
class CorsConfigTest {

	private static final String FRONT = "http://localhost:3000";

	@Autowired
	private MockMvc mockMvc;

	private ResultActions preflight(String origin, String method) throws Exception {
		return mockMvc.perform(options("/api/members/me")
			.header(HttpHeaders.ORIGIN, origin)
			.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, method)
			.header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization,content-type"));
	}

	@ParameterizedTest
	@ValueSource(strings = {FRONT, "https://linkdrawer.example"})
	void 허용한_주소는_토큰_없이_사전_요청을_통과하고_쿠키를_보낼_수_있다(String origin) throws Exception {
		for (String method : new String[] {"GET", "POST", "PUT", "PATCH", "DELETE"}) {
			preflight(origin, method)
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin))
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
		}
	}

	@ParameterizedTest
	@ValueSource(strings = {"https://evil.example", "http://localhost:3001", "https://localhost:3000", "null"})
	void 다른_주소는_막는다(String origin) throws Exception {
		preflight(origin, "GET")
			.andExpect(status().isForbidden())
			.andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
		mockMvc.perform(post("/api/auth/refresh").header(HttpHeaders.ORIGIN, origin))
			.andExpect(status().isForbidden())
			.andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
	}

	@Test
	void 에러_응답도_프론트가_읽을_수_있다() throws Exception {
		mockMvc.perform(get("/api/members/me").header(HttpHeaders.ORIGIN, FRONT))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value(40100))
			.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONT));
	}

	@Test
	void 주소가_비어_있으면_서버를_켜지_않는다() {
		assertThatThrownBy(() -> new CorsConfig().corsConfigurationSource(List.of()))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("FRONTEND_ORIGINS");
	}

	@ParameterizedTest
	@ValueSource(strings = {"*", "https://*.example.com", "https://example.com/", "https://example.com/login",
		"example.com", "ftp://example.com", "https://", "https://exa mple.com", ""})
	void 주소_형식이_잘못되면_서버를_켜지_않는다(String origin) {
		assertThatThrownBy(() -> new CorsConfig().corsConfigurationSource(List.of(FRONT, origin)))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("FRONTEND_ORIGINS");
	}

	@ParameterizedTest
	@ValueSource(strings = {FRONT, "https://example.com", "https://www.example.com:8443", "http://127.0.0.1:3000"})
	void 올바른_주소는_받는다(String origin) {
		assertThatCode(() -> new CorsConfig().corsConfigurationSource(List.of(origin))).doesNotThrowAnyException();
	}
}
