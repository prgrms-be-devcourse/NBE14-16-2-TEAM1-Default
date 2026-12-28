package com.linkproject.tag.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;

import java.sql.SQLException;
import java.time.LocalDateTime;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.service.CollectionService;
import com.linkproject.global.entity.Color;
import com.linkproject.global.error.BusinessException;
import com.linkproject.global.support.TestMembers;
import com.linkproject.link.entity.Link;
import com.linkproject.member.entity.Member;
import com.linkproject.tag.dto.TagCreateRequest;
import com.linkproject.tag.dto.TagResponse;
import com.linkproject.tag.entity.LinkTag;
import com.linkproject.tag.entity.Tag;
import com.linkproject.tag.exception.TagErrorCode;
import com.linkproject.tag.repository.TagRepository;

import jakarta.persistence.EntityManager;

/** 이슈 #106 완료 조건: 대소문자 없이 중복 검사, 이름순 목록, 휴지통을 뺀 링크 수. 테스트마다 롤백한다. */
@SpringBootTest
@Transactional
class TagServiceTest {

	@Autowired
	private TagService tagService;

	@Autowired
	private CollectionService collectionService;

	@Autowired
	private TestMembers testMembers;

	@Autowired
	private EntityManager entityManager;

	@MockitoSpyBean
	private TagRepository tagRepository;

	private Member me;
	private Member other;

	@BeforeEach
	void setUp() {
		me = testMembers.create();
		other = testMembers.create();
	}

	@Test
	void 대소문자만_다른_이름은_같은_이름으로_본다() {
		create(me, "Spring");

		assertDuplicate(() -> create(me, "sPRING"));
	}

	@Test
	void 다른_회원과는_같은_이름을_쓸_수_있다() {
		create(me, "Spring");

		assertThat(create(other, "Spring").tagId()).isNotNull();
	}

	@Test
	void 미리_확인을_지나쳐도_DB_유니크_제약에_걸리면_중복이다() {
		create(me, "Spring");
		// 이름 변경과 겹쳐, 미리 하는 중복 확인을 지나친 상황
		doReturn(false).when(tagRepository).existsByMemberIdAndNameKey(any(), anyString());

		assertDuplicate(() -> create(me, "spring"));
	}

	@Test
	void 이름_중복이_아닌_제약_위반은_바꾸지_않는다() {
		DataIntegrityViolationException violation = new DataIntegrityViolationException("제약 위반",
			new ConstraintViolationException("제약 위반", new SQLException("제약 위반"), "fk_tag_member"));
		doThrow(violation).when(tagRepository).saveAndFlush(any(Tag.class));

		assertThatThrownBy(() -> create(me, "Spring")).isSameAs(violation);
	}

	@Test
	void 목록은_대소문자를_구분하지_않는_이름순이고_내_태그만_나온다() {
		create(me, "spring");
		create(me, "Java");
		create(me, "가나다");
		create(me, "Zod");
		create(me, "algorithm");
		create(other, "남의 태그");

		assertThat(tagService.getMyTags(me.getId()).items()).extracting(TagResponse::name)
			.containsExactly("algorithm", "Java", "spring", "Zod", "가나다");
	}

	@Test
	void 링크_수는_휴지통의_링크를_빼고_링크가_없는_태그도_나온다() {
		Tag spring = saveTag("Spring", Color.GREEN);
		Tag trashOnly = saveTag("Trash", Color.RED);
		saveTag("Unused", Color.GRAY);
		Link linkA = saveLink();
		Link linkB = saveLink();
		Link trashed = saveLink();
		attach(linkA, spring);
		attach(linkB, spring);
		attach(trashed, spring);
		attach(trashed, trashOnly);
		entityManager.flush();
		entityManager.createNativeQuery("update link set deleted_at = :now where id = :id")
			.setParameter("now", LocalDateTime.now())
			.setParameter("id", trashed.getId())
			.executeUpdate();
		entityManager.clear();

		assertThat(tagService.getMyTags(me.getId()).items())
			.extracting(TagResponse::name, TagResponse::color, TagResponse::linkCount)
			.containsExactly(
				tuple("Spring", Color.GREEN, 2L),
				tuple("Trash", Color.RED, 0L),
				tuple("Unused", Color.GRAY, 0L));
	}

	@Test
	void 태그와_링크_연결을_저장하면_시각이_기록된다() {
		Tag tag = saveTag("Spring", Color.GREEN);
		LinkTag linkTag = attach(saveLink(), tag);
		entityManager.flush();
		entityManager.refresh(tag);
		entityManager.refresh(linkTag);

		assertThat(tag.getCreatedAt()).isNotNull();
		assertThat(tag.getUpdatedAt()).isNotNull();
		assertThat(linkTag.getCreatedAt()).isNotNull();
	}

	private TagResponse create(Member member, String name) {
		return tagService.create(member.getId(), new TagCreateRequest(name, null));
	}

	private Tag saveTag(String name, Color color) {
		return tagRepository.save(Tag.create(me, name, color));
	}

	private Link saveLink() {
		Link link = Link.create(me, collectionService.getDefaultCollection(me.getId()), "https://spring.io", null, null);
		entityManager.persist(link);
		return link;
	}

	private LinkTag attach(Link link, Tag tag) {
		LinkTag linkTag = LinkTag.create(link, tag);
		entityManager.persist(linkTag);
		return linkTag;
	}

	private static void assertDuplicate(Runnable action) {
		assertThatThrownBy(action::run)
			.isInstanceOfSatisfying(BusinessException.class, exception ->
				assertThat(exception.getErrorCode()).isEqualTo(TagErrorCode.DUPLICATE_TAG_NAME));
	}
}
