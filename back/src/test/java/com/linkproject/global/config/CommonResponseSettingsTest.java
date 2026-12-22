package com.linkproject.global.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.linkproject.global.response.ApiResponse;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

@SpringBootTest
@AutoConfigureMockMvc
@WithMockUser
@Transactional
@Import(CommonResponseSettingsTest.SettingsTestController.class)
class CommonResponseSettingsTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private MemberRepository memberRepository;

	@Test
	void 응답_시간에는_KST_오프셋이_붙고_날짜는_그대로다() throws Exception {
		mockMvc.perform(get("/test/settings/times"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content.at").value("2026-12-17T09:00:00+09:00"))
			.andExpect(jsonPath("$.content.date").value("2026-12-31"));
	}

	@ParameterizedTest
	@ValueSource(strings = {"2026-12-17T00:00:00Z", "2026-12-17T09:00:00"})
	void 요청_시간은_오프셋이_있으면_KST로_바꾸고_없으면_KST로_받는다(String at) throws Exception {
		postTimes("{\"at\": \"" + at + "\", \"date\": \"2026-12-31\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content.at").value("2026-12-17T09:00:00+09:00"));
	}

	@Test
	void 요청_시간_형식이_틀리면_40001이다() throws Exception {
		postTimes("{\"at\": \"어제\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001));
	}

	@Test
	void size를_500으로_요청해도_100개까지만_조회한다() throws Exception {
		memberRepository.saveAll(IntStream.rangeClosed(1, 101)
			.mapToObj(i -> Member.create("member" + i + "@test.com", "{bcrypt}hash", "회원" + i))
			.toList());

		mockMvc.perform(get("/test/settings/members").param("size", "500"))
			.andExpect(jsonPath("$.content").value(100));
	}

	private ResultActions postTimes(String body) throws Exception {
		return mockMvc.perform(post("/test/settings/times").contentType(MediaType.APPLICATION_JSON).content(body));
	}

	@RestController
	@RequestMapping("/test/settings")
	static class SettingsTestController {

		@Autowired
		private MemberRepository memberRepository;

		record Times(LocalDateTime at, LocalDate date) {
		}

		@GetMapping("/times")
		ApiResponse<Times> times() {
			return ApiResponse.ok(new Times(LocalDateTime.of(2026, 12, 17, 9, 0, 0, 123_456_000),
				LocalDate.of(2026, 12, 31)));
		}

		@PostMapping("/times")
		ApiResponse<Times> echo(@RequestBody Times times) {
			return ApiResponse.ok(times);
		}

		@GetMapping("/members")
		ApiResponse<Integer> members(Pageable pageable) {
			return ApiResponse.ok(memberRepository.findAll(pageable).getNumberOfElements());
		}
	}
}
