package com.linkproject.link.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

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
import com.linkproject.global.entity.Color;
import com.linkproject.global.support.TestMembers;
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.service.LinkService;
import com.linkproject.member.entity.Member;
import com.linkproject.tag.dto.TagCreateRequest;
import com.linkproject.tag.service.TagService;

/** 이슈 #15·#17·#18: 링크 추가(201)·상세 조회(200)·수정(200)의 응답 형식과 에러 응답(400·404). */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LinkControllerTest {

	@Autowired
	private TagService tagService;

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TestMembers testMembers;

	@Autowired
	private LinkService linkService;

	private Member me;
	private RequestPostProcessor login;

	@BeforeEach
	void setUp() {
		me = testMembers.create();
		login = testMembers.loginAs(me);
	}

	@Test
	void 링크를_추가하면_201과_저장된_링크를_돌려준다() throws Exception {
		String body = """
			{"url": "https://spring.io/blog", "title": "Spring Blog", "memo": "읽어 보기"}
			""";

		mockMvc.perform(post("/api/links").with(login)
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
			.andExpect(jsonPath("$.content.previewStatus").value("PENDING"));
	}

	@Test
	void URL이_없으면_400이다() throws Exception {
		mockMvc.perform(post("/api/links").with(login)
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

		mockMvc.perform(post("/api/links").with(login)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body))
			.andExpect(status().isBadRequest());
	}

	@Test
	void 내_링크를_상세_조회하면_200과_링크를_돌려준다() throws Exception {
		Long linkId = linkService.create(me.getId(),
			new LinkCreateRequest("https://spring.io/blog", "Spring Blog", null, null, null)).linkId();

		mockMvc.perform(get("/api/links/{linkId}", linkId).with(login))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(200))
			.andExpect(jsonPath("$.content.linkId").value(linkId))
			.andExpect(jsonPath("$.content.title").value("Spring Blog"))
			.andExpect(jsonPath("$.content.tags").isEmpty());
	}

	@Test
	void 없는_링크를_상세_조회하면_404다() throws Exception {
		mockMvc.perform(get("/api/links/{linkId}", 999_999L).with(login))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value(40430))
			.andExpect(jsonPath("$.message").value("링크를 찾을 수 없습니다."))
			.andExpect(jsonPath("$.content").doesNotExist());
	}

	@Test
	void 링크를_수정하면_200과_수정된_링크를_돌려준다() throws Exception {
		Long linkId = linkService.create(me.getId(),
			new LinkCreateRequest("https://spring.io/blog", "Spring Blog", null, null, null)).linkId();

		mockMvc.perform(patch("/api/links/{linkId}", linkId).with(login)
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
			new LinkCreateRequest("https://spring.io/blog", null, null, null, null)).linkId();

		mockMvc.perform(patch("/api/links/{linkId}", linkId).with(login)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"url\": \"\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40000))
			.andExpect(jsonPath("$.content.fieldErrors[0].field").value("url"))
			.andExpect(jsonPath("$.content.fieldErrors[0].reason").value("URL을 입력해 주세요."));
	}

	@Test
	void 없는_링크를_수정하면_404다() throws Exception {
		mockMvc.perform(patch("/api/links/{linkId}", 999_999L).with(login)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"title\": \"새 제목\"}"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value(40430));
	}

	@Test
	void 링크를_삭제하면_200이고_다시_조회하면_404다() throws Exception {
		Long linkId = linkService.create(me.getId(),
			new LinkCreateRequest("https://spring.io/blog", null, null, null, null)).linkId();

		mockMvc.perform(delete("/api/links/{linkId}", linkId).with(login))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(200))
			.andExpect(jsonPath("$.content").doesNotExist());

		mockMvc.perform(get("/api/links/{linkId}", linkId).with(login))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value(40430));
	}

	@Test
	void 토큰_없이_삭제하면_401이다() throws Exception {
		mockMvc.perform(delete("/api/links/{linkId}", 1L))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value(40100));
	}

	@Test
	void 태그를_붙여_추가하고_수정하면_응답에_태그가_나온다() throws Exception {
		Long tagId = tagService.create(me.getId(), new TagCreateRequest("Spring", Color.GREEN)).tagId();

		mockMvc.perform(post("/api/links").with(login).contentType(MediaType.APPLICATION_JSON)
				.content("{\"url\": \"https://spring.io/blog\", \"tagIds\": [%d, %d]}".formatted(tagId, tagId)))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.content.tags.length()").value(1))
			.andExpect(jsonPath("$.content.tags[0].tagId").value(tagId))
			.andExpect(jsonPath("$.content.tags[0].name").value("Spring"))
			.andExpect(jsonPath("$.content.tags[0].color").value("GREEN"));

		Long linkId = linkService.create(me.getId(),
			new LinkCreateRequest("https://spring.io/blog", null, null, null, List.of(tagId))).linkId();
		patchTags(linkId, "[]")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content.tags").isEmpty());
		patchTags(linkId, "[999999]")
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value(40480));
	}

	@Test
	void 태그가_중복을_빼고_10개를_넘거나_null이_섞여_있으면_400이다() throws Exception {
		Long linkId = linkService.create(me.getId(),
			new LinkCreateRequest("https://spring.io/blog", null, null, null, null)).linkId();

		patchTags(linkId, "[1,2,3,4,5,6,7,8,9,10,11]")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40000))
			.andExpect(jsonPath("$.content.fieldErrors[0].field").value("tagIds"))
			.andExpect(jsonPath("$.content.fieldErrors[0].reason").value("태그는 최대 10개까지 붙일 수 있습니다."));
		patchTags(linkId, "[1,1,2,3,4,5,6,7,8,9,10]")
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value(40480));
		patchTags(linkId, "[null]")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40000))
			.andExpect(jsonPath("$.content.fieldErrors[0].reason").value("태그 ID를 입력해 주세요."));
	}

	private ResultActions patchTags(Long linkId, String tagIds) throws Exception {
		return mockMvc.perform(patch("/api/links/{linkId}", linkId).with(login)
			.contentType(MediaType.APPLICATION_JSON).content("{\"tagIds\": " + tagIds + "}"));
	}
}
