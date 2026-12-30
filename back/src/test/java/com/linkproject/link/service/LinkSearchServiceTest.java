package com.linkproject.link.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.exception.CollectionErrorCode;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.entity.Color;
import com.linkproject.global.error.BusinessException;
import com.linkproject.global.error.CommonErrorCode;
import com.linkproject.global.error.ErrorCode;
import com.linkproject.global.response.PageResponse;
import com.linkproject.global.support.TestMembers;
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.dto.LinkSearchRequest;
import com.linkproject.link.dto.LinkSummary;
import com.linkproject.link.dto.LinkTagResponse;
import com.linkproject.member.entity.Member;
import com.linkproject.tag.entity.Tag;
import com.linkproject.tag.repository.TagRepository;

import jakarta.persistence.EntityManager;

@SpringBootTest
@Transactional
class LinkSearchServiceTest {

	private static final Sort LATEST = Sort.by(Sort.Direction.DESC, "createdAt");

	@Autowired
	private LinkSearchService linkSearchService;

	@Autowired
	private LinkService linkService;

	@Autowired
	private TestMembers testMembers;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private TagRepository tagRepository;

	@Autowired
	private EntityManager entityManager;

	private Member me;

	@BeforeEach
	void setUp() {
		me = testMembers.create();
	}

	@Test
	void 제목과_URL과_메모에서_찾는다() {
		save("https://a.com", "스프링 정리", null);
		save("https://b.com/스프링", "나", null);
		save("https://c.com", "다", "스프링 기본값");
		save("https://d.com", "자바", "메모");

		assertThat(titles(keyword("스프링"))).containsExactlyInAnyOrder("스프링 정리", "나", "다");
	}

	@Test
	void 태그_이름에서도_찾는다() {
		Tag tag = tagRepository.save(Tag.create(me, "Spring", Color.GRAY));
		saveWithTags("인증 정리", List.of(tag.getId()));
		save("https://b.com", "자바", null);

		assertThat(titles(keyword("spr"))).containsExactly("인증 정리");
	}

	@Test
	void 여러_태그가_검색어와_맞아도_링크는_한_번만_나온다() {
		Tag spring = tagRepository.save(Tag.create(me, "스프링", Color.GRAY));
		Tag security = tagRepository.save(Tag.create(me, "스프링 시큐리티", Color.GRAY));
		saveWithTags("인증 정리", List.of(spring.getId(), security.getId()));

		PageResponse<LinkSummary> page = search(keyword("스프링"), LATEST);

		assertThat(page.items()).hasSize(1);
		assertThat(page.totalElements()).isEqualTo(1);
	}

	@Test
	void 띄어_쓴_단어가_서로_다른_곳에_있어도_모두_있으면_찾는다() {
		Tag tag = tagRepository.save(Tag.create(me, "인증", Color.GRAY));
		saveWithTags("스프링 시큐리티 로그인", List.of(tag.getId()));
		save("https://b.com", "스프링 정리", null);

		assertThat(titles(keyword("인증 스프링"))).containsExactly("스프링 시큐리티 로그인");
		assertThat(titles(keyword("스프링  로그인"))).containsExactly("스프링 시큐리티 로그인");
	}

	@Test
	void 앞의_열_단어로만_찾는다() {
		save("https://a.com", "하나 둘 셋 넷 다섯 여섯 일곱 여덟 아홉 열", null);

		assertThat(titles(keyword("하나 둘 셋 넷 다섯 여섯 일곱 여덟 아홉 열 없음"))).hasSize(1);
		assertThat(titles(keyword("하나 둘 셋 넷 다섯 여섯 일곱 여덟 아홉 없음"))).isEmpty();
	}

	@Test
	void 띄어쓰기가_달라도_찾는다() {
		Tag tag = tagRepository.save(Tag.create(me, "예외 처리", Color.GRAY));
		saveWithTags("태그", List.of(tag.getId()));
		save("https://b.com", "예외 처리 전략", null);
		save("https://c.com", "메모", "예외 처리 참고");
		save("https://d.com", "예외처리", null);
		save("https://e.com", "예외", null);

		assertThat(titles(keyword("예외처리"))).containsExactlyInAnyOrder("태그", "예외 처리 전략", "메모", "예외처리");
		assertThat(titles(keyword("예외 처리"))).containsExactlyInAnyOrder("태그", "예외 처리 전략", "메모", "예외처리");
	}

	@Test
	void 대소문자를_구분하지_않는다() {
		save("https://a.com", "Spring Security", null);
		save("https://b.com", "Java", null);

		assertThat(titles(keyword("sPRING"))).containsExactly("Spring Security");
	}

	@ParameterizedTest
	@CsvSource({"100%, 100% 정리", "a_b, a_b 정리", "c:\\d, c:\\d 정리"})
	void 특수문자를_일반_문자로_찾는다(String keyword, String expected) {
		save("https://a.com", "100% 정리", null);
		save("https://b.com", "1000 정리", null);
		save("https://c.com", "a_b 정리", null);
		save("https://d.com", "axb 정리", null);
		save("https://e.com", "c:\\d 정리", null);

		assertThat(titles(keyword(keyword))).containsExactly(expected);
	}

	@Test
	void 검색어의_앞뒤_공백은_지우고_찾는다() {
		save("https://a.com", "스프링", null);
		save("https://b.com", "자바", null);

		assertThat(titles(keyword(" 스프링 "))).containsExactly("스프링");
	}

	@ParameterizedTest
	@ValueSource(strings = {"\u3000", "\u00a0", "\t"})
	void 특수한_공백으로_띄어도_단어를_나눠_찾는다(String space) {
		save("https://a.com", "스프링 시큐리티 로그인", null);

		assertThat(titles(keyword(space + "스프링" + space + "로그인" + space))).hasSize(1);
		assertThat(titles(keyword(space))).isEmpty();
	}

	@Test
	void 검색어와_필터가_모두_비어_있으면_아무것도_나오지_않는다() {
		save("https://a.com", "스프링", null);

		assertThat(titles(keyword(null))).isEmpty();
		assertThat(titles(keyword("  "))).isEmpty();
	}

	@Test
	void 검색어_없이_필터만으로_찾는다() {
		Collection drawer = collectionRepository.save(Collection.create(me, "개발"));
		update("read_at", LocalDateTime.now(), save("https://a.com", "읽음", null));
		update("created_at", LocalDateTime.of(2026, 1, 1, 0, 0), save("https://b.com", "오래됨", null));
		linkService.create(me.getId(), new LinkCreateRequest("https://c.com", "개발 서랍", null, drawer.getId(), null));

		assertThat(titles(new LinkSearchRequest(null, drawer.getId(), null, null))).containsExactly("개발 서랍");
		assertThat(titles(new LinkSearchRequest(null, null, true, null))).containsExactly("읽음");
		assertThat(titles(new LinkSearchRequest(null, null, null, LocalDate.of(2026, 1, 2))))
			.containsExactlyInAnyOrder("읽음", "개발 서랍");
	}

	@Test
	void 고른_서랍에서만_찾는다() {
		Collection drawer = collectionRepository.save(Collection.create(me, "개발"));
		save("https://a.com", "스프링 미분류", null);
		linkService.create(me.getId(), new LinkCreateRequest("https://b.com", "스프링 개발", null, drawer.getId(), null));

		assertThat(titles(new LinkSearchRequest("스프링", drawer.getId(), null, null))).containsExactly("스프링 개발");
		assertThat(titles(keyword("스프링"))).hasSize(2);
	}

	@Test
	void 읽은_링크와_안_읽은_링크를_나눠_찾는다() {
		Long readLink = save("https://a.com", "스프링 읽음", null);
		save("https://b.com", "스프링 안 읽음", null);
		update("read_at", LocalDateTime.now(), readLink);

		assertThat(titles(new LinkSearchRequest("스프링", null, true, null))).containsExactly("스프링 읽음");
		assertThat(titles(new LinkSearchRequest("스프링", null, false, null))).containsExactly("스프링 안 읽음");
	}

	@Test
	void 고른_날짜의_자정부터_저장한_링크를_찾는다() {
		update("created_at", LocalDateTime.of(2026, 12, 9, 23, 59, 59), save("https://a.com", "스프링 전날", null));
		update("created_at", LocalDateTime.of(2026, 12, 10, 0, 0), save("https://b.com", "스프링 고른 날", null));

		assertThat(titles(new LinkSearchRequest("스프링", null, null, LocalDate.of(2026, 12, 10))))
			.containsExactly("스프링 고른 날");
	}

	@Test
	void 보낸_조건을_모두_만족하는_링크만_나온다() {
		Long readLink = save("https://a.com", "스프링 읽음", null);
		update("read_at", LocalDateTime.now(), readLink);
		save("https://b.com", "스프링 안 읽음", null);
		save("https://c.com", "자바 안 읽음", null);

		assertThat(titles(new LinkSearchRequest("스프링", null, false, null))).containsExactly("스프링 안 읽음");
	}

	@Test
	void 남의_링크와_휴지통의_링크는_나오지_않는다() {
		Member other = testMembers.create();
		linkService.create(other.getId(), new LinkCreateRequest("https://a.com", "스프링 남의 것", null, null, null));
		linkService.delete(me.getId(), save("https://b.com", "스프링 버린 것", null));
		save("https://c.com", "스프링 내 것", null);

		PageResponse<LinkSummary> page = search(keyword("스프링"), LATEST);

		assertThat(page.items()).extracting(LinkSummary::title).containsExactly("스프링 내 것");
		assertThat(page.totalElements()).isEqualTo(1);
	}

	@Test
	void 남의_서랍이면_서랍을_찾을_수_없다() {
		Collection others = collectionRepository.save(Collection.create(testMembers.create(), "남의 서랍"));

		assertErrorCode(() -> search(new LinkSearchRequest("스프링", others.getId(), null, null), LATEST),
			CollectionErrorCode.COLLECTION_NOT_FOUND);
	}

	@Test
	void 서랍의_링크_목록과_같은_규칙으로_정렬한다() {
		LocalDateTime sameTime = LocalDateTime.of(2026, 12, 10, 9, 0);
		update("created_at", sameTime, save("https://a.com", "스프링 먼저", null));
		update("created_at", sameTime, save("https://b.com", "스프링 나중", null));

		assertThat(titles(keyword("스프링"))).containsExactly("스프링 나중", "스프링 먼저");
		assertErrorCode(() -> search(keyword("스프링"), Sort.by("url")), CommonErrorCode.INVALID_INPUT);
	}

	@Test
	void 링크마다_자기_태그를_담는다() {
		Tag tag = tagRepository.save(Tag.create(me, "인증", Color.GRAY));
		saveWithTags("태그 있음", List.of(tag.getId()));
		save("https://b.com", "태그 없음", null);

		assertThat(search(keyword("태그"), Sort.by("title")).items())
			.extracting(link -> link.tags().stream().map(LinkTagResponse::name).toList())
			.containsExactly(List.of(), List.of("인증"));
	}

	private LinkSearchRequest keyword(String keyword) {
		return new LinkSearchRequest(keyword, null, null, null);
	}

	private List<String> titles(LinkSearchRequest request) {
		return search(request, LATEST).items().stream().map(LinkSummary::title).toList();
	}

	private PageResponse<LinkSummary> search(LinkSearchRequest request, Sort sort) {
		return linkSearchService.search(me.getId(), request, PageRequest.of(0, 20, sort));
	}

	private Long save(String url, String title, String memo) {
		return linkService.create(me.getId(), new LinkCreateRequest(url, title, memo, null, null)).linkId();
	}

	private Long saveWithTags(String title, List<Long> tagIds) {
		return linkService.create(me.getId(), new LinkCreateRequest("https://tag.com", title, null, null, tagIds))
			.linkId();
	}

	private void update(String column, LocalDateTime value, Long linkId) {
		entityManager.flush();
		entityManager.createNativeQuery("update link set " + column + " = :value where id = :id")
			.setParameter("value", value).setParameter("id", linkId).executeUpdate();
		entityManager.clear();
	}

	private void assertErrorCode(Runnable action, ErrorCode expected) {
		assertThatThrownBy(action::run)
			.isInstanceOf(BusinessException.class)
			.extracting(exception -> ((BusinessException)exception).getErrorCode())
			.isEqualTo(expected);
	}
}
