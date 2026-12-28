package com.linkproject.global.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.stereotype.Service;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.linkproject.global.error.FieldErrorsContent.FieldErrorItem;
import com.linkproject.link.exception.LinkErrorCode;
import com.linkproject.member.repository.MemberRepository;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@SpringBootTest
@AutoConfigureMockMvc
@WithMockUser
@Import({GlobalExceptionHandlerTest.ErrorTestController.class, GlobalExceptionHandlerTest.ValidatedTestService.class})
class GlobalExceptionHandlerTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void 비즈니스_예외는_에러_코드의_HTTP_상태와_code_message로_응답한다() throws Exception {
		expectFail(mockMvc.perform(get("/test/errors/business")), 404, 40430, "링크를 찾을 수 없습니다.");
	}

	@Test
	void 비즈니스_예외에_문구를_직접_넣으면_code와_HTTP_상태는_그대로고_message만_바뀐다() throws Exception {
		expectFail(mockMvc.perform(get("/test/errors/business-message")), 404, 40430, "10시 30분 이후에 다시 요청해 주세요.");
	}

	@Test
	void 비즈니스_예외에_content가_있으면_함께_응답한다() throws Exception {
		expectFail(mockMvc.perform(get("/test/errors/business-content")), 400, 40000, "입력값이 올바르지 않습니다.")
			.andExpect(jsonPath("$.content.fieldErrors[0].field").value("sort"));
	}

	@Test
	void 요청_본문_검증에_실패하면_어긴_규칙마다_필드_오류를_응답한다() throws Exception {
		expectFail(postJson("{\"title\": \"ABCD\"}"), 400, 40000, "입력값이 올바르지 않습니다.")
			.andExpect(jsonPath("$.content.fieldErrors", hasSize(3)))
			.andExpect(jsonPath("$.content.fieldErrors[?(@.field == 'url')].reason").value("URL을 입력해 주세요."))
			.andExpect(jsonPath("$.content.fieldErrors[?(@.field == 'title')]", hasSize(2)));
	}

	@Test
	void 요청_파라미터_검증에_실패하면_파라미터_이름으로_알려준다() throws Exception {
		expectFail(mockMvc.perform(get("/test/errors/param").param("size", "0")), 400, 40000, "입력값이 올바르지 않습니다.")
			.andExpect(jsonPath("$.content.fieldErrors[0].field").value("size"))
			.andExpect(jsonPath("$.content.fieldErrors[0].reason").value("size는 1 이상입니다."));
	}

	@Test
	void Validated_빈의_검증에_실패하면_파라미터_이름이나_필드_경로로_알려준다() throws Exception {
		expectFail(mockMvc.perform(get("/test/errors/service-param")), 400, 40000, "입력값이 올바르지 않습니다.")
			.andExpect(jsonPath("$.content.fieldErrors[0].field").value("size"));
		mockMvc.perform(get("/test/errors/service-body"))
			.andExpect(jsonPath("$.code").value(40000))
			.andExpect(jsonPath("$.content.fieldErrors[0].field").value("items[0].url"))
			.andExpect(jsonPath("$.content.fieldErrors[0].reason").value("항목 URL을 입력해 주세요."));
	}

	@Test
	void 요청_값의_타입이_틀리면_40001이다() throws Exception {
		expectFail(mockMvc.perform(get("/test/errors/param").param("size", "abc")), 400, 40001,
			"요청 값의 타입이 올바르지 않습니다.");
		expectFail(mockMvc.perform(get("/test/errors/model").param("page", "abc")), 400, 40001,
			"요청 값의 타입이 올바르지 않습니다.");
	}

	@Test
	void 본문의_JSON_문법은_맞고_enum_값이_틀리면_40001이다() throws Exception {
		expectFail(postJson("{\"url\": \"https://spring.io\", \"level\": \"WRONG\"}"), 400, 40001,
			"요청 값의 타입이 올바르지 않습니다.");
	}

	@ParameterizedTest
	@ValueSource(strings = {"{\"url\": ", "", "   ", "[]"})
	void 본문을_객체로_읽을_수_없으면_40003이다(String body) throws Exception {
		expectFail(postJson(body), 400, 40003, "요청 본문을 읽을 수 없습니다.");
	}

	@Test
	void 없는_필드로_정렬하면_40000이다() throws Exception {
		expectFail(mockMvc.perform(get("/test/errors/sort").param("sort", "foo,asc")), 400, 40000,
			"입력값이 올바르지 않습니다.")
			.andExpect(jsonPath("$.content.fieldErrors[0].field").value("sort"));
	}

	@Test
	@ExtendWith(OutputCaptureExtension.class)
	void 응답할_수_없는_형식을_요청하면_에러_로그_없이_406이다(CapturedOutput output) throws Exception {
		mockMvc.perform(get("/test/errors/param").param("size", "1").accept(MediaType.APPLICATION_XML))
			.andExpect(status().isNotAcceptable())
			.andExpect(content().string(""));

		assertThat(output).doesNotContain("처리하지 못한 예외", "Failure in @ExceptionHandler");
	}

	@Test
	void 에러_응답은_Accept_헤더와_관계없이_JSON이다() throws Exception {
		mockMvc.perform(get("/test/errors/business").accept(MediaType.APPLICATION_XML))
			.andExpect(status().isNotFound())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
			.andExpect(jsonPath("$.code").value(40430));
	}

	@Test
	void 필수_요청_값이_없으면_40002다() throws Exception {
		expectFail(mockMvc.perform(get("/test/errors/param")), 400, 40002, "필수 요청 값이 없습니다.");
		expectFail(mockMvc.perform(get("/test/errors/cookie")), 400, 40002, "필수 요청 값이 없습니다.");
	}

	@Test
	void 경로_변수_이름이_매핑과_다르면_서버_오류다() throws Exception {
		expectFail(mockMvc.perform(get("/test/errors/path-mismatch/1")), 500, 50000, "서버 오류가 발생했습니다.");
	}

	@Test
	void 없는_주소는_40400이다() throws Exception {
		expectFail(mockMvc.perform(get("/api/no-such-path")), 404, 40400, "요청한 주소를 찾을 수 없습니다.");
	}

	@Test
	void 지원하지_않는_메서드는_40500이다() throws Exception {
		expectFail(mockMvc.perform(delete("/test/errors/business")), 405, 40500, "지원하지 않는 요청 방식입니다.");
	}

	@Test
	void JSON이_아닌_본문은_41500이다() throws Exception {
		expectFail(mockMvc.perform(post("/test/errors/body").contentType(MediaType.TEXT_PLAIN).content("url")),
			415, 41500, "지원하지 않는 형식입니다.");
	}

	@Test
	void 컨트롤러_안에서_난_권한_오류는_40300이다() throws Exception {
		expectFail(mockMvc.perform(get("/test/errors/denied")), 403, 40300, "접근 권한이 없습니다.");
	}

	@Test
	void 처리하지_못한_예외는_50000이고_예외_내용을_응답에_넣지_않는다() throws Exception {
		expectFail(mockMvc.perform(get("/test/errors/unexpected")), 500, 50000, "서버 오류가 발생했습니다.")
			.andExpect(content().string(not(containsString("IllegalStateException"))))
			.andExpect(content().string(not(containsString("내부 정보"))))
			.andExpect(content().string(not(containsString("at com.linkproject"))));
	}

	private ResultActions postJson(String body) throws Exception {
		return mockMvc.perform(post("/test/errors/body").contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private static ResultActions expectFail(ResultActions actions, int httpStatus, int code, String message)
		throws Exception {
		return actions
			.andExpect(status().is(httpStatus))
			.andExpect(jsonPath("$.code").value(code))
			.andExpect(jsonPath("$.message").value(message))
			.andExpect(code == 40000 ? jsonPath("$.content").exists() : jsonPath("$.content").value(nullValue()));
	}

	enum Level {
		LOW, HIGH
	}

	record Body(
		@NotBlank(message = "URL을 입력해 주세요.") String url,
		@Size(max = 3, message = "제목은 최대 3자입니다.")
		@Pattern(regexp = "[a-z]*", message = "제목은 영문 소문자만 쓸 수 있습니다.") String title,
		Level level
	) {
	}

	record Search(Integer page) {
	}

	record Item(@NotBlank(message = "항목 URL을 입력해 주세요.") String url) {
	}

	record Items(@Valid List<Item> items) {
	}

	@Service
	@Validated
	public static class ValidatedTestService {

		public void checkSize(@Min(1) int size) {
		}

		public void checkItems(@Valid Items items) {
		}
	}

	@RestController
	@RequestMapping("/test/errors")
	static class ErrorTestController {

		@Autowired
		private ValidatedTestService validatedTestService;

		@Autowired
		private MemberRepository memberRepository;

		@GetMapping("/sort")
		long sort(Pageable pageable) {
			return memberRepository.findAll(pageable).getTotalElements();
		}

		@GetMapping("/business")
		void business() {
			throw new BusinessException(LinkErrorCode.LINK_NOT_FOUND);
		}

		@GetMapping("/business-message")
		void businessWithMessage() {
			throw BusinessException.withMessage(LinkErrorCode.LINK_NOT_FOUND, "10시 30분 이후에 다시 요청해 주세요.");
		}

		@GetMapping("/business-content")
		void businessWithContent() {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT,
				new FieldErrorsContent(List.of(new FieldErrorItem("sort", "정렬할 수 없는 값입니다."))));
		}

		@PostMapping("/body")
		Body body(@Valid @RequestBody Body body) {
			return body;
		}

		@GetMapping("/param")
		int param(@RequestParam @Min(value = 1, message = "size는 1 이상입니다.") int size) {
			return size;
		}

		@GetMapping("/path-mismatch/{id}")
		long pathMismatch(@PathVariable("linkId") long id) {
			return id;
		}

		@GetMapping("/model")
		Search model(@ModelAttribute Search search) {
			return search;
		}

		@GetMapping("/cookie")
		String cookie(@CookieValue("refreshToken") String value) {
			return value;
		}

		@GetMapping("/service-param")
		void serviceParam() {
			validatedTestService.checkSize(0);
		}

		@GetMapping("/service-body")
		void serviceBody() {
			validatedTestService.checkItems(new Items(List.of(new Item(""))));
		}

		@GetMapping("/denied")
		void denied() {
			throw new AccessDeniedException("권한 없음");
		}

		@GetMapping("/unexpected")
		void unexpected() {
			throw new IllegalStateException("내부 정보가 담긴 메시지");
		}
	}
}
