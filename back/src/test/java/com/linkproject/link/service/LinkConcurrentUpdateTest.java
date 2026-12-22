package com.linkproject.link.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;

import java.sql.SQLException;
import java.util.Optional;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.dto.LinkUpdateRequest;
import com.linkproject.link.entity.Link;
import com.linkproject.link.exception.LinkErrorCode;
import com.linkproject.link.repository.LinkRepository;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

import jakarta.persistence.EntityManager;

/**
 * #81 리뷰: 같은 링크를 동시에 고칠 때. 미리 하는 URL 중복 검사를 지나친 요청(동시 요청)이 DB 유니크 제약에 걸리면 409로 바꾸고,
 * 다른 요청이 바꾼 컬럼을 이전 값으로 덮어쓰지 않는다. 테스트마다 롤백한다.
 */
@SpringBootTest
@Transactional
class LinkConcurrentUpdateTest {

	@Autowired
	private LinkService linkService;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private EntityManager entityManager;

	@MockitoSpyBean
	private LinkRepository linkRepository;

	private Member me;
	private Collection collection;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "민지"));
		collection = collectionRepository.save(Collection.create(me, "개발 공부"));
	}

	@Test
	void 추가할_때_미리_확인을_지나쳐도_DB_유니크_제약에_걸리면_409다() {
		save("https://spring.io/blog");
		// 동시에 들어온 두 번째 요청이 첫 요청 저장 전에 중복 확인을 마친 상황
		doReturn(false).when(linkRepository).existsByCollectionIdAndUrlHash(any(), anyString());

		assertDuplicate(() -> save("https://spring.io/blog"));
	}

	@Test
	void 수정할_때_미리_확인을_지나쳐도_DB_유니크_제약에_걸리면_409다() {
		save("https://spring.io/blog");
		Long linkId = save("https://kotlinlang.org");
		doReturn(false).when(linkRepository).existsByCollectionIdAndUrlHash(any(), anyString());

		assertDuplicate(() -> linkService.update(me.getId(), linkId,
			new LinkUpdateRequest("https://spring.io/blog", null, null)));
	}

	@Test
	void URL_중복이_아닌_제약_위반은_409로_바꾸지_않는다() {
		DataIntegrityViolationException other = violation("fk_link_member");
		doThrow(other).when(linkRepository).saveAndFlush(any(Link.class));

		assertThatThrownBy(() -> save("https://spring.io/blog")).isSameAs(other);
	}

	@Test
	void 제약_이름은_DB가_붙이는_스키마_표기와_대소문자에_상관없이_알아본다() {
		assertThat(LinkService.translateDuplicateUrl(violation("uk_link_collection_url_hash")))
			.isInstanceOf(BusinessException.class);
		assertThat(LinkService.translateDuplicateUrl(violation("PUBLIC.UK_LINK_COLLECTION_URL_HASH_INDEX_2")))
			.isInstanceOf(BusinessException.class);
		assertThat(LinkService.translateDuplicateUrl(violation("fk_link_member")))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void 제목을_고쳐도_다른_요청이_바꾼_메모는_덮어쓰지_않는다() {
		Long linkId = save("https://spring.io/blog");
		entityManager.flush();
		entityManager.clear();
		// 이 요청이 링크를 읽어 둔 뒤, 다른 요청이 메모를 바꾸고 먼저 저장한 상황
		entityManager.find(Link.class, linkId);
		entityManager.createNativeQuery("update link set memo = '다른 요청이 쓴 메모' where id = :id")
			.setParameter("id", linkId)
			.executeUpdate();

		linkService.update(me.getId(), linkId, new LinkUpdateRequest(null, "새 제목", null));
		entityManager.clear();

		Link link = entityManager.find(Link.class, linkId);
		assertThat(link.getTitle()).isEqualTo("새 제목");
		assertThat(link.getMemo()).isEqualTo("다른 요청이 쓴 메모");
	}

	@Test
	void 같은_링크를_동시에_지우면_늦은_요청은_404다() {
		Long linkId = save("https://spring.io/blog");
		loadThenDeleteByOtherRequest(linkId);

		assertNotFound(() -> linkService.delete(me.getId(), linkId));
	}

	@Test
	void 수정하는_사이_링크가_지워지면_404다() {
		Long linkId = save("https://spring.io/blog");
		loadThenDeleteByOtherRequest(linkId);

		assertNotFound(() -> linkService.update(me.getId(), linkId, new LinkUpdateRequest(null, "새 제목", null)));
	}

	/** 이 요청이 링크를 읽어 둔 뒤, 다른 요청이 같은 링크를 먼저 지운 상황을 만든다. */
	private void loadThenDeleteByOtherRequest(Long linkId) {
		entityManager.flush();
		entityManager.clear();
		Link loaded = entityManager.find(Link.class, linkId);
		doReturn(Optional.of(loaded)).when(linkRepository).findByIdAndMemberId(linkId, me.getId());
		entityManager.createNativeQuery("delete from link where id = :id")
			.setParameter("id", linkId)
			.executeUpdate();
	}

	private Long save(String url) {
		return linkService.create(me.getId(), new LinkCreateRequest(url, null, null, collection.getId())).linkId();
	}

	private void assertDuplicate(Runnable action) {
		assertThatThrownBy(action::run)
			.isInstanceOfSatisfying(BusinessException.class, exception ->
				assertThat(exception.getErrorCode()).isEqualTo(LinkErrorCode.DUPLICATE_LINK_URL));
	}

	private void assertNotFound(Runnable action) {
		assertThatThrownBy(action::run)
			.isInstanceOfSatisfying(BusinessException.class, exception ->
				assertThat(exception.getErrorCode()).isEqualTo(LinkErrorCode.LINK_NOT_FOUND));
	}

	private static DataIntegrityViolationException violation(String constraintName) {
		ConstraintViolationException cause =
			new ConstraintViolationException("제약 위반", new SQLException("제약 위반"), constraintName);
		return new DataIntegrityViolationException("제약 위반", cause);
	}
}
