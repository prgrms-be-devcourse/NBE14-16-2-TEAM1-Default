package com.linkproject.global.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Swagger 문서(/v3/api-docs)에 공통 설정이 들어가는지 확인한다. */
@SpringBootTest
@AutoConfigureMockMvc
class SpringDocConfigTest {

	@Autowired
	private MockMvc mockMvc;

	private ResultActions apiDocs() throws Exception {
		return mockMvc.perform(get("/v3/api-docs"));
	}

	@Test
	void 문서_제목은_서비스_이름이다() throws Exception {
		apiDocs().andExpect(jsonPath("$.info.title").value("링크서랍 API"));
	}

	@Test
	void 태그는_정한_순서대로_한_번씩만_나온다() throws Exception {
		apiDocs().andExpect(jsonPath("$.tags[*].name").value(Matchers.contains("Auth", "Member", "Collection", "Link",
			"Reminder", "Todo", "Agent", "Briefing", "Admin")));
	}
}
