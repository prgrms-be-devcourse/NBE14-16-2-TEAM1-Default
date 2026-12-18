package com.linkproject.global.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.linkproject.member.entity.Role;

@SpringBootTest
@AutoConfigureMockMvc
@Import(LoginMemberTest.TestController.class)
class LoginMemberTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void 인증된_요청이면_로그인한_회원의_ID를_받는다() throws Exception {
		AuthMember member = new AuthMember(7L, Role.USER);
		var auth = UsernamePasswordAuthenticationToken.authenticated(member, null, member.authorities());

		mockMvc.perform(get("/test/login-member").with(authentication(auth)))
				.andExpect(status().isOk())
				.andExpect(content().string("7"));
	}

	@Test
	void 인증되지_않은_요청이면_null이_들어온다() throws Exception {
		mockMvc.perform(get("/test/login-member"))
				.andExpect(status().isOk())
				.andExpect(content().string("anonymous"));
	}

	@Test
	void Swagger_문서에는_LoginMember_파라미터가_나오지_않는다() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.paths['/test/login-member'].get").exists())
				.andExpect(content().string(Matchers.not(Matchers.containsString("\"name\":\"member\""))));
	}

	@RestController
	static class TestController {

		@GetMapping("/test/login-member")
		String loginMember(@LoginMember AuthMember member) {
			return member == null ? "anonymous" : String.valueOf(member.memberId());
		}
	}
}
