package com.linkproject.link.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.dto.LinkDetailResponse;
import com.linkproject.link.entity.EnrichStatus;
import com.linkproject.link.exception.LinkErrorCode;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

import jakarta.persistence.EntityManager;

/** 이슈 #17 완료 조건: 내 링크의 모든 필드, 없는 링크·남의 링크 404, 마감 여부(어제·오늘·내일·없음). */
@SpringBootTest
@Transactional
class LinkDetailServiceTest {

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
	private Long linkId;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "민지"));
		collection = collectionRepository.save(Collection.create(me, "개발 공부"));
		linkId = linkService.create(me.getId(),
			new LinkCreateRequest("https://spring.io/blog", "Spring Blog", "메모", collection.getId())).linkId();
	}

	@Test
	void 내_링크는_모든_필드가_채워져_나온다() {
		LocalDateTime readAt = LocalDateTime.of(2026, 12, 20, 9, 0);
		LocalDate dueDate = LocalDate.now().plusDays(7);
		execute("update link set read_at = :value where id = :id", readAt);
		execute("update link set due_date = :value where id = :id", dueDate);
		execute("update link set summary = :value where id = :id", "3줄 요약");
		execute("update link set enrich_status = :value where id = :id", "FAILED");
		execute("update link set enrich_error = :value where id = :id", "페이지를 가져오지 못했습니다.");
		execute("update link set suggested_collection_name = :value where id = :id", "백엔드");

		LinkDetailResponse response = linkService.getLink(me.getId(), linkId);

		assertThat(response.linkId()).isEqualTo(linkId);
		assertThat(response.url()).isEqualTo("https://spring.io/blog");
		assertThat(response.title()).isEqualTo("Spring Blog");
		assertThat(response.memo()).isEqualTo("메모");
		assertThat(response.collectionId()).isEqualTo(collection.getId());
		assertThat(response.collectionName()).isEqualTo("개발 공부");
		assertThat(response.favorite()).isFalse();
		assertThat(response.read()).isTrue();
		assertThat(response.readAt()).isEqualTo(readAt);
		assertThat(response.dueDate()).isEqualTo(dueDate);
		assertThat(response.overdue()).isFalse();
		assertThat(response.summary()).isEqualTo("3줄 요약");
		assertThat(response.enrichStatus()).isEqualTo(EnrichStatus.FAILED);
		assertThat(response.enrichError()).isEqualTo("페이지를 가져오지 못했습니다.");
		assertThat(response.suggestedCollectionName()).isEqualTo("백엔드");
		assertThat(response.createdAt()).isNotNull();
		assertThat(response.updatedAt()).isNotNull();
	}

	@Test
	void 없는_링크면_링크를_찾을_수_없다() {
		assertNotFound(() -> linkService.getLink(me.getId(), linkId + 1000));
	}

	@Test
	void 남의_링크면_링크를_찾을_수_없다() {
		Member stranger = memberRepository.save(Member.create("other@test.com", "{bcrypt}hash", "남"));

		assertNotFound(() -> linkService.getLink(stranger.getId(), linkId));
	}

	@Test
	void 마감일이_어제면_마감이다() {
		assertThat(overdueWhenDueDate(LocalDate.now().minusDays(1))).isTrue();
	}

	@Test
	void 마감일이_오늘이면_마감이_아니다() {
		assertThat(overdueWhenDueDate(LocalDate.now())).isFalse();
	}

	@Test
	void 마감일이_내일이면_마감이_아니다() {
		assertThat(overdueWhenDueDate(LocalDate.now().plusDays(1))).isFalse();
	}

	@Test
	void 마감일이_없으면_마감이_아니다() {
		assertThat(linkService.getLink(me.getId(), linkId).overdue()).isFalse();
	}

	private boolean overdueWhenDueDate(LocalDate dueDate) {
		execute("update link set due_date = :value where id = :id", dueDate);
		return linkService.getLink(me.getId(), linkId).overdue();
	}

	/** 아직 기능이 없는 값(읽은 시각·마감일·AI 결과)을 SQL로 바꾸고, 다음 조회가 DB에서 다시 읽도록 비운다. */
	private void execute(String sql, Object value) {
		entityManager.flush();
		entityManager.createNativeQuery(sql).setParameter("value", value).setParameter("id", linkId).executeUpdate();
		entityManager.clear();
	}

	private void assertNotFound(Runnable action) {
		assertThatThrownBy(action::run)
			.isInstanceOf(BusinessException.class)
			.extracting(exception -> ((BusinessException)exception).getErrorCode())
			.isEqualTo(LinkErrorCode.LINK_NOT_FOUND);
	}
}
