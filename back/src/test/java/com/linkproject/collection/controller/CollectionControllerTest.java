package com.linkproject.collection.controller;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.security.AuthMember;
import com.linkproject.member.entity.Member;
import com.linkproject.member.entity.Role;
import com.linkproject.member.repository.MemberRepository;

/** 이슈 #20: POST·GET /api/collections 응답 형식(201·200)과 입력값·중복·미인증(401) 에러 응답. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CollectionControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private CollectionRepository collectionRepository;

	private UsernamePasswordAuthenticationToken login;

	@BeforeEach
	void setUp() {
		Member me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "채운"));
		collectionRepository.save(Collection.createDefault(me));

		AuthMember authMember = new AuthMember(me.getId(), Role.USER);
		login = UsernamePasswordAuthenticationToken.authenticated(authMember, null, authMember.authorities());
	}

	@Test
	void 서랍을_만들면_201과_만든_서랍을_돌려준다() throws Exception {
		create("{\"name\": \"  개발 공부  \"}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.code").value(200))
				.andExpect(jsonPath("$.content.collectionId").isNumber())
				.andExpect(jsonPath("$.content.name").value("개발 공부"))
				.andExpect(jsonPath("$.content.isDefault").value(false));
	}

	@Test
	void 이름이_공백뿐이면_400과_name_필드_오류다() throws Exception {
		create("{\"name\": \"   \"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value(40000))
				.andExpect(jsonPath("$.content.fieldErrors[0].field").value("name"))
				.andExpect(jsonPath("$.content.fieldErrors[0].reason").value("서랍 이름을 입력해 주세요."));
	}

	@Test
	void 이름이_20자를_넘으면_400이다() throws Exception {
		create("{\"name\": \"" + "가".repeat(21) + "\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value(40000))
				.andExpect(jsonPath("$.content.fieldErrors[0].reason").value("서랍 이름은 최대 20자입니다."));
	}

	@Test
	void 앞뒤_공백을_빼고_20자면_만들_수_있다() throws Exception {
		create("{\"name\": \"  " + "가".repeat(20) + "  \"}")
				.andExpect(status().isCreated());
	}

	@Test
	void 같은_이름이면_409다() throws Exception {
		create("{\"name\": \"개발 공부\"}");

		create("{\"name\": \"개발 공부\"}")
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value(40920))
				.andExpect(jsonPath("$.message").value("이미 같은 이름의 저장소가 있습니다."))
				.andExpect(jsonPath("$.content").doesNotExist());
	}

	@Test
	void 내_서랍_목록은_미분류가_맨_위다() throws Exception {
		create("{\"name\": \"개발 공부\"}");

		mockMvc.perform(get("/api/collections").with(authentication(login)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.code").value(200))
				.andExpect(jsonPath("$.content.length()").value(2))
				.andExpect(jsonPath("$.content[0].name").value(Collection.DEFAULT_NAME))
				.andExpect(jsonPath("$.content[0].isDefault").value(true))
				.andExpect(jsonPath("$.content[1].name").value("개발 공부"))
				.andExpect(jsonPath("$.content[1].isDefault").value(false));
	}

	@Test
	void 토큰_없이_서랍을_만들면_401이다() throws Exception {
		mockMvc.perform(post("/api/collections")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\": \"개발 공부\"}"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value(40100));
	}

	@Test
	void 토큰_없이_서랍_목록을_보면_401이다() throws Exception {
		mockMvc.perform(get("/api/collections"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value(40100));
	}

	private ResultActions create(String body) throws Exception {
		return mockMvc.perform(post("/api/collections").with(authentication(login))
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));
	}
}
