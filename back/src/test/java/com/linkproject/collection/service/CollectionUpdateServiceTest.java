package com.linkproject.collection.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.dto.CollectionCreateRequest;
import com.linkproject.collection.dto.CollectionDetailResponse;
import com.linkproject.collection.dto.CollectionUpdateRequest;
import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.exception.CollectionErrorCode;
import com.linkproject.global.entity.Color;
import com.linkproject.global.error.BusinessException;
import com.linkproject.global.error.ErrorCode;
import com.linkproject.global.support.TestMembers;
import com.linkproject.link.entity.Link;
import com.linkproject.link.repository.LinkRepository;
import com.linkproject.member.entity.Member;

import jakarta.persistence.EntityManager;

/** 이슈 #21 완료 조건: 상세의 링크 수는 휴지통을 빼고, 보낸 값만 바꾸며, 지금과 같은 이름을 보내도 성공한다. 테스트마다 롤백한다. */
@SpringBootTest
@Transactional
class CollectionUpdateServiceTest {

	@Autowired
	private CollectionService collectionService;

	@Autowired
	private LinkRepository linkRepository;

	@Autowired
	private TestMembers testMembers;

	@Autowired
	private EntityManager entityManager;

	private Member me;
	private Long collectionId;

	@BeforeEach
	void setUp() {
		me = testMembers.create();
		collectionId = collectionService.create(me.getId(), new CollectionCreateRequest("개발 공부", Color.BLUE))
				.collectionId();
	}

	@Test
	void 상세의_링크_수는_이_서랍의_링크만_세고_휴지통은_뺀다() {
		Collection collection = collectionService.getMyCollection(me.getId(), collectionId);
		saveLink(collection);
		saveLink(collection);
		saveLink(collection).moveToTrash(LocalDateTime.now());
		saveLink(collectionService.getDefaultCollection(me.getId()));

		assertThat(collectionService.getDetail(me.getId(), collectionId).linkCount()).isEqualTo(2);
		assertThat(update("백엔드", null).linkCount()).isEqualTo(2);
	}

	@Test
	void 보낸_값만_바꾼다() {
		assertThat(update("백엔드", null)).extracting(CollectionDetailResponse::name, CollectionDetailResponse::color)
				.containsExactly("백엔드", Color.BLUE);
		assertThat(update(null, Color.PINK)).extracting(CollectionDetailResponse::name, CollectionDetailResponse::color)
				.containsExactly("백엔드", Color.PINK);
		update(null, null);

		entityManager.flush();
		entityManager.clear();
		assertThat(collectionService.getDetail(me.getId(), collectionId))
				.extracting(CollectionDetailResponse::name, CollectionDetailResponse::color)
				.containsExactly("백엔드", Color.PINK);
	}

	@Test
	void 지금과_같은_이름을_보내도_성공하고_대소문자만_바꿀_수도_있다() {
		assertThat(update("개발 공부", null).name()).isEqualTo("개발 공부");
		assertThat(update("java", null).name()).isEqualTo("java");
		assertThat(update("Java", null).name()).isEqualTo("Java");
	}

	@Test
	void 미분류도_이름과_색상을_바꿀_수_있고_기본_서랍으로_남는다() {
		Long defaultId = collectionService.getDefaultCollection(me.getId()).getId();

		CollectionDetailResponse response = collectionService.update(me.getId(), defaultId,
				new CollectionUpdateRequest("임시 보관", Color.RED));

		assertThat(response.name()).isEqualTo("임시 보관");
		assertThat(response.isDefault()).isTrue();
		assertThat(collectionService.getDefaultCollection(me.getId()).getId()).isEqualTo(defaultId);
	}

	@Test
	void 내_다른_서랍과_같은_이름이면_40920이고_색상도_바뀌지_않는다() {
		assertErrorCode(() -> update(Collection.DEFAULT_NAME, Color.RED),
				CollectionErrorCode.DUPLICATE_COLLECTION_NAME);

		assertThat(collectionService.getDetail(me.getId(), collectionId).color()).isEqualTo(Color.BLUE);
	}

	@Test
	void 남의_서랍과는_같은_이름을_쓸_수_있고_남의_서랍은_보거나_바꿀_수_없다() {
		Member other = testMembers.create();
		collectionService.create(other.getId(), new CollectionCreateRequest("백엔드", null));

		assertThat(update("백엔드", null).name()).isEqualTo("백엔드");
		assertErrorCode(() -> collectionService.getDetail(other.getId(), collectionId),
				CollectionErrorCode.COLLECTION_NOT_FOUND);
		assertErrorCode(() -> collectionService.update(other.getId(), collectionId,
				new CollectionUpdateRequest("빼앗기", null)), CollectionErrorCode.COLLECTION_NOT_FOUND);
	}

	private CollectionDetailResponse update(String name, Color color) {
		return collectionService.update(me.getId(), collectionId, new CollectionUpdateRequest(name, color));
	}

	private Link saveLink(Collection collection) {
		return linkRepository.save(Link.create(me, collection, "https://spring.io/blog", null, null));
	}

	private static void assertErrorCode(Runnable action, ErrorCode expected) {
		assertThatThrownBy(action::run)
				.isInstanceOfSatisfying(BusinessException.class, exception ->
						assertThat(exception.getErrorCode()).isEqualTo(expected));
	}
}
