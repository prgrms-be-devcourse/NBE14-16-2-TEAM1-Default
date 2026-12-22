package com.linkproject.link.controller;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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

/** 이슈 #16: GET /api/collections/{id}/links의 파라미터 전달과 PageResponse 응답 형식. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CollectionLinkControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private LinkService linkService;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private CollectionRepository collectionRepository;

	private Collection collection;
	private UsernamePasswordAuthenticationToken login;

	@BeforeEach
	void setUp() {
		Member me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "민지"));
		collection = collectionRepository.save(Collection.createDefault(me));
		linkService.create(me.getId(), new LinkCreateRequest("https://b.com", "B", "메모", null));
		linkService.create(me.getId(), new LinkCreateRequest("https://a.com", "A", null, null));

		AuthMember authMember = new AuthMember(me.getId(), Role.USER);
		login = UsernamePasswordAuthenticationToken.authenticated(authMember, null, authMember.authorities());
	}

	@Test
	void 서랍의_링크_목록을_페이지_형식으로_돌려준다() throws Exception {
		mockMvc.perform(get("/api/collections/{id}/links", collection.getId()).with(authentication(login)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(200))
			.andExpect(jsonPath("$.content.items.length()").value(2))
			.andExpect(jsonPath("$.content.items[0].linkId").isNumber())
			.andExpect(jsonPath("$.content.items[0].collectionName").value(Collection.DEFAULT_NAME))
			.andExpect(jsonPath("$.content.items[0].overdue").value(false))
			.andExpect(jsonPath("$.content.page").value(0))
			.andExpect(jsonPath("$.content.size").value(20))
			.andExpect(jsonPath("$.content.totalElements").value(2))
			.andExpect(jsonPath("$.content.hasNext").value(false));
	}

	@Test
	void 정렬과_페이지_크기를_파라미터로_받는다() throws Exception {
		mockMvc.perform(get("/api/collections/{id}/links", collection.getId()).with(authentication(login))
				.param("sort", "title,asc")
				.param("size", "1"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content.items.length()").value(1))
			.andExpect(jsonPath("$.content.items[0].title").value("A"))
			.andExpect(jsonPath("$.content.totalPages").value(2))
			.andExpect(jsonPath("$.content.hasNext").value(true));
	}

	@Test
	void 읽음_필터를_파라미터로_받는다() throws Exception {
		mockMvc.perform(get("/api/collections/{id}/links", collection.getId()).with(authentication(login))
				.param("read", "true"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content.items.length()").value(0))
			.andExpect(jsonPath("$.content.totalElements").value(0));
	}

	@Test
	void 허용하지_않은_정렬이면_400과_fieldErrors를_돌려준다() throws Exception {
		mockMvc.perform(get("/api/collections/{collectionId}/links", collection.getId())
				.with(authentication(login))
				.param("sort", "url,desc"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40000))
			.andExpect(jsonPath("$.content.fieldErrors[0].field").value("sort"));
	}
}
