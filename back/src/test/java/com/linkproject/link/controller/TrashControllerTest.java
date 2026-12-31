package com.linkproject.link.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.entity.Collection;
import com.linkproject.global.support.TestMembers;
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.service.LinkService;
import com.linkproject.member.entity.Member;

/** 이슈 #109, #110: 휴지통 조회·링크 복구·영구 삭제·비우기의 응답 형식과 에러 응답. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TrashControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TestMembers testMembers;

	@Autowired
	private LinkService linkService;

	private RequestPostProcessor login;
	private Long linkId;

	@BeforeEach
	void setUp() {
		Member me = testMembers.create();
		login = testMembers.loginAs(me);
		linkId = linkService.create(me.getId(),
			new LinkCreateRequest("https://spring.io/blog", "Spring Blog", null, null, null)).linkId();
		linkService.delete(me.getId(), linkId);
	}

	@Test
	void 휴지통을_조회한다_sort는_무시한다() throws Exception {
		mockMvc.perform(get("/api/trash/links").param("sort", "unknown,asc").with(login))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content.items[0].linkId").value(linkId))
			.andExpect(jsonPath("$.content.items[0].title").value("Spring Blog"))
			.andExpect(jsonPath("$.content.items[0].url").value("https://spring.io/blog"))
			.andExpect(jsonPath("$.content.items[0].collectionName").value(Collection.DEFAULT_NAME))
			.andExpect(jsonPath("$.content.items[0].deletedAt").isNotEmpty())
			.andExpect(jsonPath("$.content.items[0].autoDeleteAt").isNotEmpty())
			.andExpect(jsonPath("$.content.size").value(20))
			.andExpect(jsonPath("$.content.totalElements").value(1));
	}

	@Test
	void 복구하면_휴지통에서_빠지고_다시_복구하면_404다() throws Exception {
		restore("{\"linkIds\": [" + linkId + "]}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(200));

		mockMvc.perform(get("/api/trash/links").with(login))
			.andExpect(jsonPath("$.content.totalElements").value(0));
		restore("{\"linkIds\": [" + linkId + "]}")
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value(40430));
	}

	@Test
	void 링크를_고르지_않으면_400이다() throws Exception {
		for (String body : new String[] {"{}", "{\"linkIds\": []}", "{\"linkIds\": [null]}"}) {
			restore(body)
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value(40000));
			deletePermanently(body)
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value(40000));
		}
	}

	@Test
	void 영구_삭제하면_휴지통에서_빠지고_다시_지우면_404다() throws Exception {
		deletePermanently("{\"linkIds\": [" + linkId + "]}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(200));

		mockMvc.perform(get("/api/trash/links").with(login))
			.andExpect(jsonPath("$.content.totalElements").value(0));
		deletePermanently("{\"linkIds\": [" + linkId + "]}")
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value(40430));
	}

	@Test
	void 휴지통을_비우고_이미_비어_있어도_200이다() throws Exception {
		for (int i = 0; i < 2; i++) {
			mockMvc.perform(delete("/api/trash/links").with(login))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.code").value(200));
			mockMvc.perform(get("/api/trash/links").with(login))
				.andExpect(jsonPath("$.content.totalElements").value(0));
		}
	}

	private ResultActions restore(String body) throws Exception {
		return perform("/api/trash/links/restore", body);
	}

	private ResultActions deletePermanently(String body) throws Exception {
		return perform("/api/trash/links/delete", body);
	}

	private ResultActions perform(String url, String body) throws Exception {
		return mockMvc.perform(post(url).with(login)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}
}
