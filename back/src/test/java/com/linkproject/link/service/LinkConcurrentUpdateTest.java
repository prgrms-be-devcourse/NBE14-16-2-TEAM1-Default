package com.linkproject.link.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.dto.LinkUpdateRequest;
import com.linkproject.link.entity.Link;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

import jakarta.persistence.EntityManager;

/**
 * 같은 링크를 동시에 고칠 때, 다른 요청이 바꾼 컬럼을 이전 값으로 덮어쓰지 않는다. 테스트마다 롤백한다.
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

	private Member me;
	private Collection collection;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "민지"));
		collection = collectionRepository.save(Collection.create(me, "개발 공부"));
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

		linkService.update(me.getId(), linkId, new LinkUpdateRequest(null, "새 제목", null, null, null, null));
		entityManager.flush();
		entityManager.clear();

		Link link = entityManager.find(Link.class, linkId);
		assertThat(link.getTitle()).isEqualTo("새 제목");
		assertThat(link.getMemo()).isEqualTo("다른 요청이 쓴 메모");
	}

	private Long save(String url) {
		return linkService.create(me.getId(), new LinkCreateRequest(url, null, null, collection.getId(), null)).linkId();
	}
}
