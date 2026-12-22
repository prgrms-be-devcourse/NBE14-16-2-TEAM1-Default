package com.linkproject.global.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityConfigTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Test
	void API_문서는_인증_없이_열린다() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk());
	}

	@Test
	void 공개_경로가_아니면_토큰_없이_부를_수_없다() throws Exception {
		// 없는 주소인지 알려 주지 않고 401로 막는다
		mockMvc.perform(get("/api/not-exist"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value(40100));
	}

	@Test
	void 세션을_만들지_않고_같은_출처_frame만_허용한다() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
				.andExpect(request().sessionAttributeDoesNotExist("SPRING_SECURITY_CONTEXT"))
				.andExpect(header().string("X-Frame-Options", "SAMEORIGIN"));
	}

	@Test
	void 비밀번호는_BCrypt로_해시하고_원문과_비교할_수_있다() {
		String encoded = passwordEncoder.encode("Password1!");

		assertThat(encoded).isNotEqualTo("Password1!").startsWith("$2");
		assertThat(passwordEncoder.matches("Password1!", encoded)).isTrue();
		assertThat(passwordEncoder.matches("wrong", encoded)).isFalse();
	}
}
