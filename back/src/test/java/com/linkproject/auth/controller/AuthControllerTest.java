package com.linkproject.auth.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.member.repository.MemberRepository;

/** 이슈 #11 완료 조건: 성공 201, 중복 이메일 409 DUPLICATE_EMAIL, 입력값 오류 400 INVALID_INPUT + fieldErrors. */
@SpringBootTest
@AutoConfigureMockMvc
class AuthControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private CollectionRepository collectionRepository;

	@AfterEach
	void tearDown() {
		collectionRepository.deleteAllInBatch();
		memberRepository.deleteAllInBatch();
	}

	private ResultActions signup(String email, String password, String nickname) throws Exception {
		String body = """
			{"email":"%s","password":"%s","nickname":"%s"}
			""".formatted(email, password, nickname);
		return mockMvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content(body));
	}

	@Test
	void 가입에_성공하면_201과_회원_ID를_돌려준다() throws Exception {
		signup("user@example.com", "Password1!", "링크왕")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.code").value(200))
			.andExpect(jsonPath("$.message").value(Matchers.nullValue()))
			.andExpect(jsonPath("$.content.memberId").isNumber());
	}

	@Test
	void 이미_가입된_이메일이면_409_DUPLICATE_EMAIL이다() throws Exception {
		signup("user@example.com", "Password1!", "링크왕");

		signup("USER@example.com", "Password1!", "다른이")
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40910))
			.andExpect(jsonPath("$.message").value("이미 가입된 이메일입니다."))
			.andExpect(jsonPath("$.content").value(Matchers.nullValue()));
	}

	@Test
	void 입력값이_규칙에_맞지_않으면_400_INVALID_INPUT과_fieldErrors다() throws Exception {
		signup("not-an-email", "short", "링크!")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40000))
			.andExpect(jsonPath("$.content.fieldErrors[*].field",
				Matchers.containsInAnyOrder("email", "password", "nickname")));
	}
}
