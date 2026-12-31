package com.linkproject.link.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.entity.Collection;
import com.linkproject.global.support.TestMembers;
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.service.LinkService;
import com.linkproject.member.entity.Member;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LinkSearchControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private LinkService linkService;

	@Autowired
	private TestMembers testMembers;

	private RequestPostProcessor login;

	@BeforeEach
	void setUp() {
		Member me = testMembers.create();
		linkService.create(me.getId(), new LinkCreateRequest("https://a.com", "Spring A", null, null, null));
		linkService.create(me.getId(), new LinkCreateRequest("https://b.com", "Spring B", null, null, null));
		linkService.create(me.getId(), new LinkCreateRequest("https://c.com", "Java", null, null, null));
		login = testMembers.loginAs(me);
	}

	@Test
	void 조건과_정렬과_페이지를_파라미터로_받는다() throws Exception {
		mockMvc.perform(get("/api/links").with(login)
				.param("keyword", "spring")
				.param("read", "false")
				.param("savedFrom", LocalDate.now().toString())
				.param("sort", "title,asc")
				.param("size", "1"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content.items.length()").value(1))
			.andExpect(jsonPath("$.content.items[0].title").value("Spring A"))
			.andExpect(jsonPath("$.content.items[0].collectionName").value(Collection.DEFAULT_NAME))
			.andExpect(jsonPath("$.content.totalElements").value(2))
			.andExpect(jsonPath("$.content.hasNext").value(true));
	}

	@Test
	void 조건을_하나도_보내지_않으면_빈_페이지를_돌려준다() throws Exception {
		mockMvc.perform(get("/api/links").with(login))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content.items.length()").value(0))
			.andExpect(jsonPath("$.content.totalElements").value(0));
	}

	@Test
	void 날짜_형식이_틀리면_40001이다() throws Exception {
		mockMvc.perform(get("/api/links").with(login).param("savedFrom", "12월 1일"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001));
	}
}
