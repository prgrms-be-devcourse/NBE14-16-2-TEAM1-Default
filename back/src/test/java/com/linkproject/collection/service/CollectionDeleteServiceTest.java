package com.linkproject.collection.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.dto.CollectionCreateRequest;
import com.linkproject.collection.dto.CollectionDeleteResponse;
import com.linkproject.collection.dto.LinkAction;
import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.exception.CollectionErrorCode;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.entity.Color;
import com.linkproject.global.error.BusinessException;
import com.linkproject.global.error.ErrorCode;
import com.linkproject.global.support.TestMembers;
import com.linkproject.link.dto.LinkUpdateRequest;
import com.linkproject.link.entity.Link;
import com.linkproject.link.exception.LinkErrorCode;
import com.linkproject.link.repository.LinkRepository;
import com.linkproject.link.service.LinkService;
import com.linkproject.link.service.TrashService;
import com.linkproject.member.entity.Member;
import com.linkproject.tag.dto.TagCreateRequest;
import com.linkproject.tag.service.TagService;

import jakarta.persistence.EntityManager;

/** 이슈 #23 완료 조건: 휴지통 링크만 있으면 방법 없이 지우고, 기존 삭제일·읽음·태그를 유지한다. 테스트마다 롤백한다. */
@SpringBootTest
@Transactional
class CollectionDeleteServiceTest {

	private static final LocalDateTime BEFORE = LocalDateTime.of(2026, 12, 20, 9, 0);

	@Autowired
	private CollectionDeleteService collectionDeleteService;

	@Autowired
	private CollectionService collectionService;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private LinkRepository linkRepository;

	@Autowired
	private LinkService linkService;

	@Autowired
	private TrashService trashService;

	@Autowired
	private TagService tagService;

	@Autowired
	private TestMembers testMembers;

	@Autowired
	private EntityManager entityManager;

	private Member me;
	private Collection defaultCollection;
	private Collection study;

	@BeforeEach
	void setUp() {
		me = testMembers.create();
		defaultCollection = collectionService.getDefaultCollection(me.getId());
		study = createCollection("개발 공부");
	}

	@Test
	void DELETE면_링크를_휴지통으로_옮기고_복구하면_미분류로_돌아간다() {
		Long first = save(study);
		Long second = save(study);

		assertThat(delete(LinkAction.DELETE)).isEqualTo(new CollectionDeleteResponse(study.getId(), 2));

		assertThat(collectionRepository.existsById(study.getId())).isFalse();
		assertThat(reload(first).getDeletedAt()).isNotNull();
		assertThat(reload(first).getCollectionId()).isEqualTo(defaultCollection.getId());
		trashService.restore(me.getId(), List.of(first, second));
		assertThat(reload(second).getDeletedAt()).isNull();
		assertThat(reload(second).getCollectionId()).isEqualTo(defaultCollection.getId());
	}

	@Test
	void MOVE면_링크를_미분류로_옮긴다() {
		Long linkId = save(study);

		assertThat(delete(LinkAction.MOVE).linkCount()).isEqualTo(1);

		assertThat(collectionRepository.existsById(study.getId())).isFalse();
		assertThat(reload(linkId).getDeletedAt()).isNull();
		assertThat(reload(linkId).getCollectionId()).isEqualTo(defaultCollection.getId());
	}

	@ParameterizedTest
	@EnumSource(LinkAction.class)
	void 다른_서랍의_링크는_그대로다(LinkAction linkAction) {
		Collection other = createCollection("나중에 읽기");
		Long otherLink = save(other);
		Long defaultLink = save(defaultCollection);
		save(study);

		delete(linkAction);

		assertThat(reload(otherLink).getCollectionId()).isEqualTo(other.getId());
		assertThat(reload(otherLink).getDeletedAt()).isNull();
		assertThat(reload(defaultLink).getDeletedAt()).isNull();
	}

	@Test
	void 휴지통_링크만_있거나_비어_있으면_방법을_고르지_않아도_지운다() {
		Long trashed = saveTrash(study);

		assertThat(delete(null).linkCount()).isZero();

		assertThat(reload(trashed).getCollectionId()).isEqualTo(defaultCollection.getId());
		Long empty = createCollection("빈 서랍").getId();
		assertThat(collectionDeleteService.delete(me.getId(), empty, null).linkCount()).isZero();
		assertThat(collectionRepository.existsById(empty)).isFalse();
	}

	@ParameterizedTest
	@EnumSource(LinkAction.class)
	void 기존_삭제일과_읽음과_태그와_수정일은_그대로다(LinkAction linkAction) {
		Long tagId = tagService.create(me.getId(), new TagCreateRequest("백엔드", Color.BLUE)).tagId();
		Long active = save(study);
		Long trashed = save(study);
		for (Long linkId : List.of(active, trashed)) {
			linkService.update(me.getId(), linkId, new LinkUpdateRequest(null, null, null, null, List.of(tagId), null));
		}
		entityManager.flush();
		entityManager.createQuery("update Link l set l.readAt = :before, l.updatedAt = :before where l.id in :ids")
				.setParameter("before", BEFORE).setParameter("ids", List.of(active, trashed)).executeUpdate();
		entityManager.createQuery("update Link l set l.deletedAt = :before where l.id = :id")
				.setParameter("before", BEFORE).setParameter("id", trashed).executeUpdate();
		entityManager.clear();

		delete(linkAction);

		assertThat(reload(trashed).getDeletedAt()).isEqualTo(BEFORE);
		for (Long linkId : List.of(active, trashed)) {
			assertThat(reload(linkId).getReadAt()).isEqualTo(BEFORE);
			assertThat(reload(linkId).getUpdatedAt()).isEqualTo(BEFORE);
			assertThat(countTags(linkId)).isEqualTo(1);
		}
	}

	@Test
	void 링크가_있는데_방법을_고르지_않으면_40021이고_아무것도_바뀌지_않는다() {
		Long linkId = save(study);

		assertErrorCode(() -> delete(null), CollectionErrorCode.LINK_ACTION_REQUIRED);

		assertUnchanged(linkId);
	}

	@Test
	void 미분류가_딱_500개가_되면_옮기고_휴지통_링크는_세지_않는다() {
		fill(defaultCollection, 499);
		Long linkId = save(study);
		saveTrash(study);

		assertThat(delete(LinkAction.MOVE).linkCount()).isEqualTo(1);

		assertThat(reload(linkId).getCollectionId()).isEqualTo(defaultCollection.getId());
	}

	@Test
	void 옮기면_미분류가_500개를_넘을_때는_40932이고_아무것도_바뀌지_않는다() {
		fill(defaultCollection, 499);
		Long first = save(study);
		save(study);

		assertErrorCode(() -> delete(LinkAction.MOVE), LinkErrorCode.LINK_LIMIT_EXCEEDED);

		assertUnchanged(first);
	}

	@Test
	void 미분류가_가득_차도_DELETE면_지운다() {
		fill(defaultCollection, 500);
		save(study);

		assertThat(delete(LinkAction.DELETE).linkCount()).isEqualTo(1);
	}

	@Test
	void 미분류는_이름을_바꿔도_지울_수_없다() {
		defaultCollection.rename("임시 보관");

		assertErrorCode(() -> collectionDeleteService.delete(me.getId(), defaultCollection.getId(), LinkAction.DELETE),
				CollectionErrorCode.DEFAULT_COLLECTION_NOT_DELETABLE);
	}

	@Test
	void 없거나_남의_서랍이면_40420이다() {
		Member other = testMembers.create();
		Long othersDefault = collectionService.getDefaultCollection(other.getId()).getId();

		for (Long invalid : List.of(othersDefault, Long.MAX_VALUE)) {
			assertErrorCode(() -> collectionDeleteService.delete(me.getId(), invalid, LinkAction.DELETE),
					CollectionErrorCode.COLLECTION_NOT_FOUND);
		}
		assertErrorCode(() -> collectionDeleteService.delete(other.getId(), study.getId(), LinkAction.DELETE),
				CollectionErrorCode.COLLECTION_NOT_FOUND);
	}

	private CollectionDeleteResponse delete(LinkAction linkAction) {
		return collectionDeleteService.delete(me.getId(), study.getId(), linkAction);
	}

	private Collection createCollection(String name) {
		Long id = collectionService.create(me.getId(), new CollectionCreateRequest(name, null)).collectionId();
		return collectionService.getMyCollection(me.getId(), id);
	}

	private Long save(Collection collection) {
		return linkRepository.save(newLink(collection)).getId();
	}

	private Long saveTrash(Collection collection) {
		Link link = newLink(collection);
		link.moveToTrash(BEFORE);
		return linkRepository.save(link).getId();
	}

	private void fill(Collection collection, int count) {
		linkRepository.saveAll(IntStream.range(0, count).mapToObj(i -> newLink(collection)).toList());
	}

	private Link newLink(Collection collection) {
		return Link.create(me, collection, "https://spring.io/blog", null, null);
	}

	private long countTags(Long linkId) {
		return entityManager.createQuery("select count(lt) from LinkTag lt where lt.link.id = :linkId", Long.class)
				.setParameter("linkId", linkId).getSingleResult();
	}

	private void assertUnchanged(Long linkId) {
		assertThat(reload(linkId).getCollectionId()).isEqualTo(study.getId());
		assertThat(reload(linkId).getDeletedAt()).isNull();
		assertThat(collectionRepository.existsById(study.getId())).isTrue();
	}

	/** DB에 반영한 뒤 다시 읽는다. */
	private Link reload(Long linkId) {
		entityManager.flush();
		entityManager.clear();
		return linkRepository.findById(linkId).orElseThrow();
	}

	private static void assertErrorCode(Runnable action, ErrorCode expected) {
		assertThatThrownBy(action::run)
				.isInstanceOfSatisfying(BusinessException.class, exception ->
						assertThat(exception.getErrorCode()).isEqualTo(expected));
	}
}
