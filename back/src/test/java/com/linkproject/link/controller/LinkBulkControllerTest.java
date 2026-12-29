package com.linkproject.link.controller;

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
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.support.TestMembers;
import com.linkproject.link.entity.Link;
import com.linkproject.link.repository.LinkRepository;
import com.linkproject.member.entity.Member;

/** 이슈 #25: 일괄 이동·일괄 삭제의 응답 형식과 에러 응답. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LinkBulkControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TestMembers testMembers;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private LinkRepository linkRepository;

	private RequestPostProcessor login;
	private Long collectionId;
	private Long linkId;

	@BeforeEach
	void setUp() {
		Member me = testMembers.create();
		login = testMembers.loginAs(me);
		Collection collection = collectionRepository.save(Collection.create(me, "개발 공부"));
		collectionId = collection.getId();
		linkId = linkRepository.save(Link.create(me, collection, "https://spring.io/blog", null, null)).getId();
	}

	@Test
	void 일괄_이동은_중복된_ID를_하나로_보고_200을_돌려준다() throws Exception {
		request("bulk-move", "{\"linkIds\": [%d, %d], \"collectionId\": %d}".formatted(linkId, linkId, collectionId))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(200));
	}

	@Test
	void 일괄_삭제하고_다시_삭제하면_404다() throws Exception {
		String body = "{\"linkIds\": [%d, %d]}".formatted(linkId, linkId);

		request("bulk-delete", body).andExpect(status().isOk());
		request("bulk-delete", body)
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value(40430));
	}

	@Test
	void 링크나_서랍을_고르지_않으면_400이다() throws Exception {
		request("bulk-delete", "{\"linkIds\": []}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40000));
		request("bulk-move", "{\"linkIds\": [%d]}".formatted(linkId))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.content.fieldErrors[0].field").value("collectionId"));
	}

	@Test
	void null이_여러_개여도_하나만_검사한다() throws Exception {
		request("bulk-delete", "{\"linkIds\": [null, null, null]}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40000))
			.andExpect(jsonPath("$.content.fieldErrors.length()").value(1));
	}

	private ResultActions request(String path, String body) throws Exception {
		return mockMvc.perform(post("/api/links/" + path).with(login)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}
}
