package com.linkproject.link.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.exception.CollectionErrorCode;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.global.error.CommonErrorCode;
import com.linkproject.global.error.ErrorCode;
import com.linkproject.global.response.PageResponse;
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.dto.LinkSummary;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

import jakarta.persistence.EntityManager;

/** 이슈 #16 완료 조건: 정렬 3종, 허용하지 않은 정렬 400, 읽음 필터, 페이지 정보, 남의 서랍 404, 마감 여부. */
@SpringBootTest
@Transactional
class LinkListServiceTest {

	@Autowired
	private LinkService linkService;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private EntityManager entityManager;

	private Member me;
	private Collection collection;
	private Long linkA;
	private Long linkB;
	private Long linkC;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "민지"));
		collection = collectionRepository.save(Collection.createDefault(me));

		// 제목 B·A·C를 1일·2일·3일 순서로 저장한다 (최신순이면 C, A, B / 이름순이면 A, B, C)
		linkB = saveLink("https://b.com", "B", LocalDateTime.of(2026, 12, 1, 9, 0));
		linkA = saveLink("https://a.com", "A", LocalDateTime.of(2026, 12, 2, 9, 0));
		linkC = saveLink("https://c.com", "C", LocalDateTime.of(2026, 12, 3, 9, 0));
	}

	@Test
	void 최신순으로_정렬된다() {
		PageResponse<LinkSummary> page = list(null, Sort.by(Sort.Direction.DESC, "createdAt"));

		assertThat(page.items()).extracting(LinkSummary::title).containsExactly("C", "A", "B");
	}

	@Test
	void 생성_시각이_같으면_ID_내림차순으로_정렬된다() {
		// C를 B와 같은 시각(1일)으로 바꾼다. 최신순이면 A(2일) 다음 C·B가 같은 시각이라 ID가 큰 C가 먼저
		execute("update link set created_at = :value where id = :id", LocalDateTime.of(2026, 12, 1, 9, 0), linkC);

		PageResponse<LinkSummary> page = list(null, latest());

		assertThat(page.items()).extracting(LinkSummary::title).containsExactly("A", "C", "B");
	}

	@Test
	void 오래된순으로_정렬된다() {
		PageResponse<LinkSummary> page = list(null, Sort.by(Sort.Direction.ASC, "createdAt"));

		assertThat(page.items()).extracting(LinkSummary::title).containsExactly("B", "A", "C");
	}

	@Test
	void 이름순으로_정렬된다() {
		PageResponse<LinkSummary> page = list(null, Sort.by(Sort.Direction.ASC, "title"));

		assertThat(page.items()).extracting(LinkSummary::title).containsExactly("A", "B", "C");
	}

	@Test
	void 허용하지_않은_정렬은_잘못된_입력이다() {
		assertErrorCode(() -> list(null, Sort.by(Sort.Direction.ASC, "url")), CommonErrorCode.INVALID_INPUT);
		assertErrorCode(() -> list(null, Sort.by(Sort.Direction.DESC, "title")), CommonErrorCode.INVALID_INPUT);
	}

	@Test
	void 정렬을_두_개_이상_보내면_잘못된_입력이다() {
		Sort twoSorts = Sort.by(Sort.Order.asc("title"), Sort.Order.desc("createdAt"));

		assertErrorCode(() -> list(null, twoSorts), CommonErrorCode.INVALID_INPUT);
	}

	@Test
	void 읽음_필터로_읽은_것과_안_읽은_것을_나눠_본다() {
		execute("update link set read_at = :value where id = :id", LocalDateTime.of(2026, 12, 4, 9, 0), linkA);

		assertThat(list(true, latest()).items()).extracting(LinkSummary::title).containsExactly("A");
		assertThat(list(false, latest()).items()).extracting(LinkSummary::title).containsExactly("C", "B");
		assertThat(list(null, latest()).items()).hasSize(3);
	}

	@Test
	void 페이지_정보가_맞다() {
		PageResponse<LinkSummary> first = linkService.getCollectionLinks(me.getId(), collection.getId(), null,
			PageRequest.of(0, 2, latest()));

		assertThat(first.items()).extracting(LinkSummary::title).containsExactly("C", "A");
		assertThat(first.page()).isZero();
		assertThat(first.size()).isEqualTo(2);
		assertThat(first.totalElements()).isEqualTo(3);
		assertThat(first.totalPages()).isEqualTo(2);
		assertThat(first.hasNext()).isTrue();
	}

	@Test
	void 다른_서랍의_링크는_나오지_않는다() {
		Collection other = collectionRepository.save(Collection.create(me, "개발 공부"));
		linkService.create(me.getId(), new LinkCreateRequest("https://other.com", "다른 서랍", null, other.getId()));

		assertThat(list(null, latest()).items()).extracting(LinkSummary::title).containsExactly("C", "A", "B");
	}

	@Test
	void 남의_서랍이면_서랍을_찾을_수_없다() {
		Member stranger = memberRepository.save(Member.create("other@test.com", "{bcrypt}hash", "남"));

		assertErrorCode(() -> linkService.getCollectionLinks(stranger.getId(), collection.getId(), null,
			PageRequest.of(0, 20, latest())), CollectionErrorCode.COLLECTION_NOT_FOUND);
	}

	@Test
	void 마감일이_오늘보다_이전이면_마감이다() {
		LocalDate today = LocalDate.now();
		execute("update link set due_date = :value where id = :id", today.minusDays(1), linkA);
		execute("update link set due_date = :value where id = :id", today, linkB);

		PageResponse<LinkSummary> page = list(null, Sort.by(Sort.Direction.ASC, "title"));

		assertThat(page.items()).extracting(LinkSummary::overdue).containsExactly(true, false, false);
	}

	private PageResponse<LinkSummary> list(Boolean read, Sort sort) {
		return linkService.getCollectionLinks(me.getId(), collection.getId(), read, PageRequest.of(0, 20, sort));
	}

	private Sort latest() {
		return Sort.by(Sort.Direction.DESC, "createdAt");
	}

	private Long saveLink(String url, String title, LocalDateTime createdAt) {
		Long linkId = linkService.create(me.getId(), new LinkCreateRequest(url, title, null, null)).linkId();
		execute("update link set created_at = :value where id = :id", createdAt, linkId);
		return linkId;
	}

	/** 아직 기능이 없는 값(읽은 시각·마감일·생성 시각)을 SQL로 바꾸고, 다음 조회가 DB에서 다시 읽도록 비운다. */
	private void execute(String sql, Object value, Long linkId) {
		entityManager.flush();
		entityManager.createNativeQuery(sql).setParameter("value", value).setParameter("id", linkId).executeUpdate();
		entityManager.clear();
	}

	private void assertErrorCode(Runnable action, ErrorCode expected) {
		assertThatThrownBy(action::run)
			.isInstanceOf(BusinessException.class)
			.extracting(exception -> ((BusinessException)exception).getErrorCode())
			.isEqualTo(expected);
	}
}
