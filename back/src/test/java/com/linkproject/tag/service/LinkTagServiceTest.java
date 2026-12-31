package com.linkproject.tag.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.dto.CollectionCreateRequest;
import com.linkproject.collection.service.CollectionService;
import com.linkproject.global.entity.Color;
import com.linkproject.global.error.BusinessException;
import com.linkproject.global.support.TestMembers;
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.dto.LinkDetailResponse;
import com.linkproject.link.dto.LinkSummary;
import com.linkproject.link.dto.LinkTagResponse;
import com.linkproject.link.dto.LinkUpdateRequest;
import com.linkproject.link.service.LinkService;
import com.linkproject.member.entity.Member;
import com.linkproject.tag.dto.TagCreateRequest;
import com.linkproject.tag.dto.TagUpdateRequest;
import com.linkproject.tag.entity.LinkTag;
import com.linkproject.tag.exception.TagErrorCode;

import jakarta.persistence.EntityManager;

/** 이슈 #108 완료 조건: 링크 추가·수정에서 태그를 붙이고 떼며, 링크를 응답할 때 태그가 이름순으로 나온다. 테스트마다 롤백한다. */
@SpringBootTest
@Transactional
class LinkTagServiceTest {

	private static final Pageable LATEST = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt"));

	@Autowired
	private LinkService linkService;

	@Autowired
	private TagService tagService;

	@Autowired
	private CollectionService collectionService;

	@Autowired
	private TestMembers testMembers;

	@Autowired
	private EntityManager entityManager;

	private Member me;
	private Long spring;
	private Long java;
	private Long algorithm;

	@BeforeEach
	void setUp() {
		me = testMembers.create();
		spring = createTag(me, "spring");
		java = createTag(me, "Java");
		algorithm = createTag(me, "algorithm");
	}

	@Test
	void 링크를_추가할_때_태그를_붙이면_추가_상세_목록에_이름순으로_나온다() {
		LinkSummary created = create(List.of(spring, java, algorithm, spring));
		flushAndClear();

		List<LinkTagResponse> expected = List.of(new LinkTagResponse(algorithm, "algorithm", Color.GRAY),
			new LinkTagResponse(java, "Java", Color.GRAY), new LinkTagResponse(spring, "spring", Color.GRAY));
		assertThat(created.tags()).isEqualTo(expected);
		assertThat(linkService.getLink(me.getId(), created.linkId()).tags()).isEqualTo(expected);
		assertThat(getList()).extracting(LinkSummary::tags).containsExactly(expected);
	}

	@Test
	void 태그를_보내지_않거나_빈_목록이면_태그_없이_저장한다() {
		assertThat(create(null).tags()).isEmpty();
		assertThat(create(List.of()).tags()).isEmpty();
	}

	@Test
	void 수정하면_보낸_목록으로_교체하고_이미_붙어_있던_연결은_그대로_둔다() {
		Long linkId = create(List.of(spring, java)).linkId();
		flushAndClear();
		LocalDateTime attachedAt = findLinkTag(linkId, java).getCreatedAt();

		assertThat(update(linkId, List.of(java, algorithm)).tags()).extracting(LinkTagResponse::tagId)
			.containsExactly(algorithm, java);
		flushAndClear();

		assertThat(findLinkTag(linkId, java).getCreatedAt()).isEqualTo(attachedAt);
		assertThat(findLinkTag(linkId, spring)).isNull();
		assertThat(linkService.getLink(me.getId(), linkId).tags()).extracting(LinkTagResponse::name)
			.containsExactly("algorithm", "Java");
	}

	@Test
	void 빈_목록을_보내면_모두_떼고_보내지_않으면_그대로_둔다() {
		Long linkId = create(List.of(spring, java)).linkId();

		assertThat(update(linkId, null).tags()).hasSize(2);
		assertThat(update(linkId, List.of()).tags()).isEmpty();
		flushAndClear();
		assertThat(linkService.getLink(me.getId(), linkId).tags()).isEmpty();
		assertThat(tagService.getMyTags(me.getId()).items()).hasSize(3);
	}

	@Test
	void 태그만_바꾸면_수정일은_그대로다() {
		Long linkId = create(List.of(spring)).linkId();
		LocalDateTime before = LocalDateTime.of(2020, 1, 1, 0, 0);
		entityManager.flush();
		entityManager.createNativeQuery("update link set updated_at = :before where id = :id")
			.setParameter("before", before).setParameter("id", linkId).executeUpdate();
		entityManager.clear();

		assertThat(update(linkId, List.of(java)).updatedAt()).isEqualTo(before);
		flushAndClear();
		assertThat(linkService.getLink(me.getId(), linkId).updatedAt()).isEqualTo(before);
	}

	@Test
	void 없거나_남의_태그가_섞여_있으면_40480이고_붙어_있던_태그는_그대로다() {
		Long othersTag = createTag(testMembers.create(), "spring");
		Long linkId = create(List.of(spring)).linkId();

		assertTagNotFound(() -> update(linkId, List.of(java, othersTag)));
		assertTagNotFound(() -> update(linkId, List.of(java, 999_999L)));
		assertTagNotFound(() -> create(List.of(othersTag)));
		flushAndClear();
		assertThat(linkService.getLink(me.getId(), linkId).tags()).extracting(LinkTagResponse::tagId)
			.containsExactly(spring);
	}

	@Test
	void 서랍_이동과_태그_교체를_함께_할_수_있다() {
		Long linkId = create(List.of(spring)).linkId();
		Long collectionId = collectionService.create(me.getId(), new CollectionCreateRequest("개발", null)).collectionId();

		LinkDetailResponse moved = linkService.update(me.getId(), linkId,
			new LinkUpdateRequest(null, null, null, collectionId, List.of(java), null));

		assertThat(moved.collectionId()).isEqualTo(collectionId);
		assertThat(moved.tags()).extracting(LinkTagResponse::tagId).containsExactly(java);
	}

	@Test
	void 태그_이름을_바꾸면_링크에도_반영된다() {
		Long linkId = create(List.of(spring)).linkId();

		tagService.update(me.getId(), spring, new TagUpdateRequest("Boot", Color.BLUE));

		assertThat(linkService.getLink(me.getId(), linkId).tags())
			.containsExactly(new LinkTagResponse(spring, "Boot", Color.BLUE));
	}

	@Test
	void 목록에_링크가_많아도_쿼리_수는_같다() {
		create(List.of(spring, java));
		long withOneLink = countListQueries();
		IntStream.range(0, 9).forEach(number -> create(List.of(java, algorithm)));

		assertThat(countListQueries()).isEqualTo(withOneLink);
		assertThat(getList()).hasSize(10).allSatisfy(link -> assertThat(link.tags()).hasSize(2));
	}

	private long countListQueries() {
		flushAndClear();
		Statistics statistics = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		try {
			statistics.clear();
			getList();
			return statistics.getPrepareStatementCount();
		} finally {
			statistics.setStatisticsEnabled(false);
		}
	}

	private List<LinkSummary> getList() {
		Long collectionId = collectionService.getDefaultCollection(me.getId()).getId();
		return linkService.getCollectionLinks(me.getId(), collectionId, null, LATEST).items();
	}

	private Long createTag(Member member, String name) {
		return tagService.create(member.getId(), new TagCreateRequest(name, null)).tagId();
	}

	private LinkSummary create(List<Long> tagIds) {
		return linkService.create(me.getId(),
			new LinkCreateRequest("https://spring.io/blog", null, null, null, tagIds));
	}

	private LinkDetailResponse update(Long linkId, List<Long> tagIds) {
		return linkService.update(me.getId(), linkId, new LinkUpdateRequest(null, null, null, null, tagIds, null));
	}

	private LinkTag findLinkTag(Long linkId, Long tagId) {
		return entityManager.find(LinkTag.class, new LinkTag.Id(linkId, tagId));
	}

	private void flushAndClear() {
		entityManager.flush();
		entityManager.clear();
	}

	private static void assertTagNotFound(Runnable action) {
		assertThatThrownBy(action::run)
			.isInstanceOfSatisfying(BusinessException.class, exception ->
				assertThat(exception.getErrorCode()).isEqualTo(TagErrorCode.TAG_NOT_FOUND));
	}
}
