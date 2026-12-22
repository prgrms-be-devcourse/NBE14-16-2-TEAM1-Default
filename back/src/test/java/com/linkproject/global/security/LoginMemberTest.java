package com.linkproject.global.security;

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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.linkproject.global.support.TestMembers;
import com.linkproject.member.entity.Member;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import(LoginMemberTest.TestController.class)
class LoginMemberTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TestMembers testMembers;

	@Test
	void 인증된_요청이면_로그인한_회원의_ID를_받는다() throws Exception {
		Member me = testMembers.create();

		mockMvc.perform(get("/test/login-member").with(testMembers.loginAs(me)))
				.andExpect(status().isOk())
				.andExpect(content().string(String.valueOf(me.getId())));
	}

	@Test
	void 인증되지_않은_요청은_Controller에_오기_전에_401이다() throws Exception {
		mockMvc.perform(get("/test/login-member"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value(40100));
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
			return String.valueOf(member.memberId());
		}
	}
}
