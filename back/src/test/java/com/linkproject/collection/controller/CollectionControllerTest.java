package com.linkproject.collection.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

import com.linkproject.collection.entity.Collection;
import com.linkproject.global.support.TestMembers;

import com.jayway.jsonpath.JsonPath;

/** 이슈 #20·#21·#94: /api/collections 생성·목록·상세·수정의 응답 형식과 입력값·없는 서랍·중복·미인증 에러 응답. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CollectionControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TestMembers testMembers;

	private RequestPostProcessor login;

	@BeforeEach
	void setUp() {
		login = testMembers.loginAs(testMembers.create());
	}

	@Test
	void 서랍을_만들면_201과_만든_서랍을_돌려준다() throws Exception {
		create("{\"name\": \"  개발 공부  \", \"color\": \"BLUE\"}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.code").value(200))
				.andExpect(jsonPath("$.content.collectionId").isNumber())
				.andExpect(jsonPath("$.content.name").value("개발 공부"))
				.andExpect(jsonPath("$.content.color").value("BLUE"))
				.andExpect(jsonPath("$.content.isDefault").value(false))
				.andExpect(jsonPath("$.content.linkCount").value(0))
				.andExpect(jsonPath("$.content.createdAt").isNotEmpty());
	}

	@Test
	void 색상을_보내지_않으면_GRAY다() throws Exception {
		create("{\"name\": \"개발 공부\"}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.content.color").value("GRAY"));
	}

	@Test
	void 없는_색상이면_400이다() throws Exception {
		create("{\"name\": \"개발 공부\", \"color\": \"BLACK\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value(40001));
	}

	/** 숫자를 받으면 "몇 번째 색상"으로 해석되어 엉뚱한 색이 저장된다. */
	@ParameterizedTest
	@ValueSource(strings = {"1", "\"1\""})
	void 색상을_숫자로_보내면_400이다(String color) throws Exception {
		create("{\"name\": \"개발 공부\", \"color\": " + color + "}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value(40001));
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
				.andExpect(jsonPath("$.message").value("이미 같은 이름의 서랍이 있습니다."))
				.andExpect(jsonPath("$.content").doesNotExist());
	}

	@Test
	void 내_서랍_목록은_미분류가_맨_위다() throws Exception {
		create("{\"name\": \"개발 공부\"}");

		mockMvc.perform(get("/api/collections").with(login))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.code").value(200))
				.andExpect(jsonPath("$.content.items.length()").value(2))
				.andExpect(jsonPath("$.content.items[0].name").value(Collection.DEFAULT_NAME))
				.andExpect(jsonPath("$.content.items[0].isDefault").value(true))
				.andExpect(jsonPath("$.content.items[1].name").value("개발 공부"))
				.andExpect(jsonPath("$.content.items[1].color").value("GRAY"))
				.andExpect(jsonPath("$.content.items[1].isDefault").value(false));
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

	@Test
	void 서랍_상세를_본다() throws Exception {
		Long collectionId = createAndGetId("개발 공부");

		mockMvc.perform(get("/api/collections/{collectionId}", collectionId).with(login))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.collectionId").value(collectionId))
				.andExpect(jsonPath("$.content.name").value("개발 공부"))
				.andExpect(jsonPath("$.content.color").value("GRAY"))
				.andExpect(jsonPath("$.content.isDefault").value(false))
				.andExpect(jsonPath("$.content.linkCount").value(0))
				.andExpect(jsonPath("$.content.createdAt").isNotEmpty());
	}

	@Test
	void 서랍을_수정하면_바뀐_서랍을_돌려준다() throws Exception {
		update(createAndGetId("개발 공부"), "{\"name\": \"  백엔드  \", \"color\": \"GREEN\"}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.name").value("백엔드"))
				.andExpect(jsonPath("$.content.color").value("GREEN"));
	}

	@Test
	void 수정할_이름이나_색상이_규칙에_맞지_않으면_400이다() throws Exception {
		Long collectionId = createAndGetId("개발 공부");

		update(collectionId, "{\"name\": \"   \"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value(40000))
				.andExpect(jsonPath("$.content.fieldErrors[0].reason").value("서랍 이름을 입력해 주세요."));
		update(collectionId, "{\"name\": \"" + "가".repeat(21) + "\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.content.fieldErrors[0].reason").value("서랍 이름은 최대 20자입니다."));
		update(collectionId, "{\"color\": \"BLACK\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value(40001));
	}

	@Test
	void 없는_서랍을_보거나_수정하면_404다() throws Exception {
		mockMvc.perform(get("/api/collections/999999").with(login))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value(40420));
		update(999_999L, "{\"name\": \"백엔드\"}")
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value(40420));
	}

	@Test
	void 다른_서랍과_같은_이름으로_바꾸면_409다() throws Exception {
		create("{\"name\": \"백엔드\"}");

		update(createAndGetId("개발 공부"), "{\"name\": \"백엔드\"}")
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value(40920));
	}

	@Test
	void 토큰_없이_상세를_보거나_수정하면_401이다() throws Exception {
		mockMvc.perform(get("/api/collections/1"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value(40100));
		mockMvc.perform(patch("/api/collections/1")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\": \"백엔드\"}"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value(40100));
	}

	private Long createAndGetId(String name) throws Exception {
		String body = create("{\"name\": \"" + name + "\"}").andReturn().getResponse().getContentAsString();
		return JsonPath.parse(body).read("$.content.collectionId", Long.class);
	}

	private ResultActions update(Long collectionId, String body) throws Exception {
		return mockMvc.perform(patch("/api/collections/{collectionId}", collectionId).with(login)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));
	}

	private ResultActions create(String body) throws Exception {
		return mockMvc.perform(post("/api/collections").with(login)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));
	}
}
