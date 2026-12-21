package com.linkproject.link.controller;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.security.AuthMember;
import com.linkproject.member.entity.Member;
import com.linkproject.member.entity.Role;
import com.linkproject.member.repository.MemberRepository;

/** 이슈 #15: POST /api/links 응답 형식(201, code 200)과 입력값 검사. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LinkControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private CollectionRepository collectionRepository;

	private UsernamePasswordAuthenticationToken login;

	@BeforeEach
	void setUp() {
		Member me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "민지"));
		collectionRepository.save(Collection.createDefault(me));

		AuthMember authMember = new AuthMember(me.getId(), Role.USER);
		login = UsernamePasswordAuthenticationToken.authenticated(authMember, null, authMember.authorities());
	}

	@Test
	void 링크를_추가하면_201과_저장된_링크를_돌려준다() throws Exception {
		String body = """
			{"url": "https://spring.io/blog", "title": "Spring Blog", "memo": "읽어 보기"}
			""";

		mockMvc.perform(post("/api/links").with(authentication(login))
				.contentType(MediaType.APPLICATION_JSON)
				.content(body))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.code").value(200))
			.andExpect(jsonPath("$.message").doesNotExist())
			.andExpect(jsonPath("$.content.linkId").isNumber())
			.andExpect(jsonPath("$.content.url").value("https://spring.io/blog"))
			.andExpect(jsonPath("$.content.title").value("Spring Blog"))
			.andExpect(jsonPath("$.content.collectionName").value(Collection.DEFAULT_NAME))
			.andExpect(jsonPath("$.content.read").value(false))
			.andExpect(jsonPath("$.content.enrichStatus").value("PENDING"));
	}

	@Test
	void URL이_없으면_400이다() throws Exception {
		mockMvc.perform(post("/api/links").with(authentication(login))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"title\": \"제목만\"}"))
			.andExpect(status().isBadRequest());
	}

	@Test
	void 제목이_100자를_넘으면_400이다() throws Exception {
		String body = "{\"url\": \"https://spring.io\", \"title\": \"" + "a".repeat(101) + "\"}";

		mockMvc.perform(post("/api/links").with(authentication(login))
				.contentType(MediaType.APPLICATION_JSON)
				.content(body))
			.andExpect(status().isBadRequest());
	}
}
