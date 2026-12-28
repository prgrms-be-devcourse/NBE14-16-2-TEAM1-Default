package com.linkproject.tag.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.global.support.TestMembers;

import tools.jackson.databind.json.JsonMapper;

/** 이슈 #106·#107: /api/tags 생성·목록·수정·삭제의 응답 형식과 입력값·없는 태그·중복·미인증 에러 응답. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TagControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TestMembers testMembers;

	@Autowired
	private JsonMapper jsonMapper;

	private RequestPostProcessor login;

	@BeforeEach
	void setUp() {
		login = testMembers.loginAs(testMembers.create());
	}

	@Test
	void 태그를_만들면_201과_만든_태그를_돌려준다() throws Exception {
		create(Map.of("name", "  Spring  ", "color", "GREEN"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.code").value(200))
			.andExpect(jsonPath("$.content.tagId").isNumber())
			.andExpect(jsonPath("$.content.name").value("Spring"))
			.andExpect(jsonPath("$.content.color").value("GREEN"))
			.andExpect(jsonPath("$.content.linkCount").value(0));
	}

	@Test
	void 색상을_보내지_않으면_GRAY다() throws Exception {
		create(Map.of("name", "Spring"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.content.color").value("GRAY"));
	}

	@Test
	void 없는_색상이면_400이다() throws Exception {
		create(Map.of("name", "Spring", "color", "BLACK"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001));
	}

	@ParameterizedTest
	@ValueSource(strings = {"한글 태그", "ㅈㅂ", "ㅠㅠ", "C++", "!\"#$%&'()*+,-./", ":;<=>?@[\\]^_`{|}~", "가나다라마바사아자차카타파하가나다라마바"})
	void 한글_영문_숫자_특수기호_중간_공백을_쓸_수_있고_20자까지다(String name) throws Exception {
		create(Map.of("name", name))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.content.name").value(name));
	}

	@Test
	void 이름이_공백뿐이면_400이다() throws Exception {
		assertNameError("   ", "태그 이름을 입력해 주세요.");
	}

	@Test
	void 이름이_20자를_넘으면_400이다() throws Exception {
		assertNameError("a".repeat(21), "태그 이름은 최대 20자입니다.");
	}

	@ParameterizedTest
	@ValueSource(strings = {"스프링🍃", "日本語", "탭\t문자"})
	void 쓸_수_없는_문자가_있으면_400이다(String name) throws Exception {
		assertNameError(name, "태그 이름은 한글, 영문, 숫자, 특수기호만 쓸 수 있습니다.");
	}

	@Test
	void 대소문자만_다른_이름이면_409다() throws Exception {
		create(Map.of("name", "Spring"));

		create(Map.of("name", "spring"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40980))
			.andExpect(jsonPath("$.message").value("이미 같은 이름의 태그가 있습니다."));
	}

	@Test
	void 내_태그_목록을_items로_돌려준다() throws Exception {
		create(Map.of("name", "Spring", "color", "GREEN"));

		mockMvc.perform(get("/api/tags").with(login))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(200))
			.andExpect(jsonPath("$.content.items.length()").value(1))
			.andExpect(jsonPath("$.content.items[0].tagId").isNumber())
			.andExpect(jsonPath("$.content.items[0].name").value("Spring"))
			.andExpect(jsonPath("$.content.items[0].color").value("GREEN"))
			.andExpect(jsonPath("$.content.items[0].linkCount").value(0));
	}

	@Test
	void 태그를_수정하면_200과_바뀐_태그를_돌려준다() throws Exception {
		int tagId = createAndGetId("Spring");

		update(tagId, Map.of("name", "  Spring Boot  ", "color", "BLUE"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(200))
			.andExpect(jsonPath("$.content.tagId").value(tagId))
			.andExpect(jsonPath("$.content.name").value("Spring Boot"))
			.andExpect(jsonPath("$.content.color").value("BLUE"))
			.andExpect(jsonPath("$.content.linkCount").value(0));
	}

	@Test
	void 수정할_이름이_규칙에_맞지_않으면_400이다() throws Exception {
		int tagId = createAndGetId("Spring");

		assertNameError(update(tagId, Map.of("name", "   ")), "태그 이름을 입력해 주세요.");
		assertNameError(update(tagId, Map.of("name", "a".repeat(21))), "태그 이름은 최대 20자입니다.");
		assertNameError(update(tagId, Map.of("name", "日本語")), "태그 이름은 한글, 영문, 숫자, 특수기호만 쓸 수 있습니다.");
	}

	@Test
	void 없는_색상으로_수정하면_400이다() throws Exception {
		update(createAndGetId("Spring"), Map.of("color", "BLACK"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001));
	}

	@Test
	void 다른_태그의_이름으로_수정하면_409다() throws Exception {
		createAndGetId("Spring");
		int tagId = createAndGetId("Java");

		update(tagId, Map.of("name", "SPRING"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40980));
	}

	@Test
	void 태그를_삭제하면_200이고_다시_수정하거나_삭제하면_404다() throws Exception {
		int tagId = createAndGetId("Spring");

		mockMvc.perform(delete("/api/tags/{tagId}", tagId).with(login))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(200))
			.andExpect(jsonPath("$.content").doesNotExist());

		update(tagId, Map.of("name", "Java"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value(40480))
			.andExpect(jsonPath("$.message").value("태그를 찾을 수 없습니다."));
		mockMvc.perform(delete("/api/tags/{tagId}", tagId).with(login))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value(40480));
	}

	@Test
	void 토큰이_없으면_401이다() throws Exception {
		mockMvc.perform(post("/api/tags").contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Spring\"}"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value(40100));
		mockMvc.perform(get("/api/tags"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value(40100));
		mockMvc.perform(patch("/api/tags/1").contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Spring\"}"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value(40100));
		mockMvc.perform(delete("/api/tags/1"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value(40100));
	}

	private void assertNameError(String name, String reason) throws Exception {
		assertNameError(create(Map.of("name", name)), reason);
	}

	private void assertNameError(ResultActions result, String reason) throws Exception {
		result
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40000))
			.andExpect(jsonPath("$.content.fieldErrors.length()").value(1))
			.andExpect(jsonPath("$.content.fieldErrors[0].field").value("name"))
			.andExpect(jsonPath("$.content.fieldErrors[0].reason").value(reason));
	}

	private int createAndGetId(String name) throws Exception {
		String response = create(Map.of("name", name)).andReturn().getResponse().getContentAsString();
		return jsonMapper.readTree(response).at("/content/tagId").asInt();
	}

	private ResultActions update(int tagId, Map<String, String> body) throws Exception {
		return mockMvc.perform(patch("/api/tags/{tagId}", tagId).with(login)
			.contentType(MediaType.APPLICATION_JSON)
			.content(jsonMapper.writeValueAsString(body)));
	}

	private ResultActions create(Map<String, String> body) throws Exception {
		return mockMvc.perform(post("/api/tags").with(login)
			.contentType(MediaType.APPLICATION_JSON)
			.content(jsonMapper.writeValueAsString(body)));
	}
}
