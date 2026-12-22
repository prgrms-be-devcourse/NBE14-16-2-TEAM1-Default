package com.linkproject.link.controller;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.service.LinkService;
import com.linkproject.member.entity.Member;
import com.linkproject.member.entity.Role;
import com.linkproject.member.repository.MemberRepository;

/** 이슈 #15·#17·#18: 링크 추가(201)·상세 조회(200)·수정(200)의 응답 형식과 에러 응답(400·404·409). */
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

	@Autowired
	private LinkService linkService;

	private Member me;
	private UsernamePasswordAuthenticationToken login;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "민지"));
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
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40000))
			.andExpect(jsonPath("$.content.fieldErrors[0].field").value("url"))
			.andExpect(jsonPath("$.content.fieldErrors[0].reason").value("URL을 입력해 주세요."));
	}

	@Test
	void 제목이_100자를_넘으면_400이다() throws Exception {
		String body = "{\"url\": \"https://spring.io\", \"title\": \"" + "a".repeat(101) + "\"}";

		mockMvc.perform(post("/api/links").with(authentication(login))
				.contentType(MediaType.APPLICATION_JSON)
				.content(body))
			.andExpect(status().isBadRequest());
	}

	@Test
	void 같은_서랍에_같은_URL이_있으면_409다() throws Exception {
		linkService.create(me.getId(), new LinkCreateRequest("https://spring.io/blog", null, null, null));

		mockMvc.perform(post("/api/links").with(authentication(login))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"url\": \"https://spring.io/blog\"}"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40930))
			.andExpect(jsonPath("$.message").value("이미 저장소에 저장된 URL입니다."));
	}

	@Test
	void 내_링크를_상세_조회하면_200과_링크를_돌려준다() throws Exception {
		Long linkId = linkService.create(me.getId(),
			new LinkCreateRequest("https://spring.io/blog", "Spring Blog", null, null)).linkId();

		mockMvc.perform(get("/api/links/{linkId}", linkId).with(authentication(login)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(200))
			.andExpect(jsonPath("$.content.linkId").value(linkId))
			.andExpect(jsonPath("$.content.title").value("Spring Blog"))
			.andExpect(jsonPath("$.content.overdue").value(false));
	}

	@Test
	void 없는_링크를_상세_조회하면_404다() throws Exception {
		mockMvc.perform(get("/api/links/{linkId}", 999_999L).with(authentication(login)))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value(40430))
			.andExpect(jsonPath("$.message").value("링크를 찾을 수 없습니다."))
			.andExpect(jsonPath("$.content").doesNotExist());
	}

	@Test
	void 링크를_수정하면_200과_수정된_링크를_돌려준다() throws Exception {
		Long linkId = linkService.create(me.getId(),
			new LinkCreateRequest("https://spring.io/blog", "Spring Blog", null, null)).linkId();

		mockMvc.perform(patch("/api/links/{linkId}", linkId).with(authentication(login))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"title\": \"새 제목\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(200))
			.andExpect(jsonPath("$.content.linkId").value(linkId))
			.andExpect(jsonPath("$.content.title").value("새 제목"))
			.andExpect(jsonPath("$.content.url").value("https://spring.io/blog"));
	}

	@Test
	void URL을_빈_값으로_수정하면_400이다() throws Exception {
		Long linkId = linkService.create(me.getId(),
			new LinkCreateRequest("https://spring.io/blog", null, null, null)).linkId();

		mockMvc.perform(patch("/api/links/{linkId}", linkId).with(authentication(login))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"url\": \"\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40000))
			.andExpect(jsonPath("$.content.fieldErrors[0].field").value("url"))
			.andExpect(jsonPath("$.content.fieldErrors[0].reason").value("URL을 입력해 주세요."));
	}

	@Test
	void 없는_링크를_수정하면_404다() throws Exception {
		mockMvc.perform(patch("/api/links/{linkId}", 999_999L).with(authentication(login))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"title\": \"새 제목\"}"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value(40430));
	}

	@Test
	void 같은_서랍에_있는_URL로_수정하면_409다() throws Exception {
		linkService.create(me.getId(), new LinkCreateRequest("https://spring.io/blog", null, null, null));
		Long linkId = linkService.create(me.getId(),
			new LinkCreateRequest("https://kotlinlang.org", null, null, null)).linkId();

		mockMvc.perform(patch("/api/links/{linkId}", linkId).with(authentication(login))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"url\": \"https://spring.io/blog\"}"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40930))
			.andExpect(jsonPath("$.message").value("이미 저장소에 저장된 URL입니다."));
	}
}
