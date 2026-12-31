package com.linkproject.reminder.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.global.entity.Color;
import com.linkproject.global.support.TestMembers;
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.service.LinkService;
import com.linkproject.member.entity.Member;
import com.linkproject.tag.dto.TagCreateRequest;
import com.linkproject.tag.service.TagService;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ReminderControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TestMembers testMembers;

	@Autowired
	private LinkService linkService;

	@Autowired
	private TagService tagService;

	private Member me;
	private Long linkId;

	@BeforeEach
	void setUp() {
		me = testMembers.create();
		Long tagId = tagService.create(me.getId(), new TagCreateRequest("Spring", Color.GREEN)).tagId();
		linkId = linkService.create(me.getId(),
			new LinkCreateRequest("https://spring.io/blog", null, null, null, List.of(tagId))).linkId();
	}

	@Test
	void 읽음_상태를_바꾸면_200과_바뀐_링크_상세를_돌려준다() throws Exception {
		changeReadStatus("{\"read\": true}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(200))
			.andExpect(jsonPath("$.content.linkId").value(linkId))
			.andExpect(jsonPath("$.content.read").value(true))
			.andExpect(jsonPath("$.content.readAt").isNotEmpty())
			.andExpect(jsonPath("$.content.tags[0].name").value("Spring"));
	}

	@Test
	void 읽음_여부가_없으면_400이다() throws Exception {
		changeReadStatus("{}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40000))
			.andExpect(jsonPath("$.content.fieldErrors[0].field").value("read"));
	}

	@Test
	void 내일을_리마인드_날짜로_지정하면_200과_바뀐_링크_상세를_돌려준다() throws Exception {
		LocalDate tomorrow = LocalDate.now().plusDays(1);

		changeRemindDate("{\"remindDate\": \"" + tomorrow + "\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(200))
			.andExpect(jsonPath("$.content.linkId").value(linkId))
			.andExpect(jsonPath("$.content.remindDate").value(tomorrow.toString()))
			.andExpect(jsonPath("$.content.tags[0].name").value("Spring"));
	}

	@Test
	void 리마인드_날짜를_null로_보내면_해제한다() throws Exception {
		changeRemindDate("{\"remindDate\": \"" + LocalDate.now().plusDays(1) + "\"}");

		changeRemindDate("{\"remindDate\": null}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content.remindDate").isEmpty());
	}

	@Test
	void 오늘을_리마인드_날짜로_지정하면_400이다() throws Exception {
		changeRemindDate("{\"remindDate\": \"" + LocalDate.now() + "\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40000))
			.andExpect(jsonPath("$.content.fieldErrors[0].field").value("remindDate"));
	}

	@Test
	void 리마인드_날짜_항목이_없으면_400이고_정해_둔_날짜가_남는다() throws Exception {
		LocalDate tomorrow = LocalDate.now().plusDays(1);
		changeRemindDate("{\"remindDate\": \"" + tomorrow + "\"}");

		changeRemindDate("{\"remind\": \"" + tomorrow.plusDays(1) + "\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001));

		assertThat(linkService.getLink(me.getId(), linkId).remindDate()).isEqualTo(tomorrow);
	}

	@Test
	void 리마인드_날짜를_빈_문자열로_보내면_400이고_정해_둔_날짜가_남는다() throws Exception {
		LocalDate tomorrow = LocalDate.now().plusDays(1);
		changeRemindDate("{\"remindDate\": \"" + tomorrow + "\"}");

		changeRemindDate("{\"remindDate\": \"\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001));

		assertThat(linkService.getLink(me.getId(), linkId).remindDate()).isEqualTo(tomorrow);
	}

	private ResultActions changeReadStatus(String body) throws Exception {
		return changeReminder("read-status", body);
	}

	private ResultActions changeRemindDate(String body) throws Exception {
		return changeReminder("remind-date", body);
	}

	private ResultActions changeReminder(String path, String body) throws Exception {
		return mockMvc.perform(put("/api/links/{linkId}/" + path, linkId)
			.with(testMembers.loginAs(me))
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}
}
