package com.linkproject.link.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.exception.LinkErrorCode;
import com.linkproject.link.repository.LinkRepository;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

import jakarta.persistence.EntityManager;

/** 이슈 #19 완료 조건: 삭제 후 상세 조회 404, 남의 링크는 404이고 지워지지 않는다, 여러 링크를 한 번에 지운다. */
@SpringBootTest
@Transactional
class LinkDeleteServiceTest {

	@Autowired
	private LinkService linkService;

	@Autowired
	private LinkRepository linkRepository;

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
	void 링크를_지우면_상세_조회가_404다() {
		Long linkId = save("https://spring.io/blog");

		linkService.delete(me.getId(), linkId);
		entityManager.flush();

		assertNotFound(() -> linkService.getLink(me.getId(), linkId));
	}

	@Test
	void 남의_링크를_지우려고_하면_404이고_지워지지_않는다() {
		Long linkId = save("https://spring.io/blog");
		Member stranger = memberRepository.save(Member.create("other@test.com", "{bcrypt}hash", "남"));

		assertNotFound(() -> linkService.delete(stranger.getId(), linkId));
		assertThat(linkRepository.existsById(linkId)).isTrue();
	}

	@Test
	void 없는_링크를_지우려고_하면_404다() {
		assertNotFound(() -> linkService.delete(me.getId(), 999_999L));
	}

	@Test
	void 여러_링크를_한_번에_지우고_나머지는_남긴다() {
		Long first = save("https://spring.io/blog");
		Long second = save("https://kotlinlang.org");
		Long kept = save("https://docs.oracle.com");

		linkService.deleteLinks(linkRepository.findAllById(List.of(first, second)));
		entityManager.flush();

		assertThat(linkRepository.findAllById(List.of(first, second, kept)))
			.extracting(link -> link.getId())
			.containsExactly(kept);
	}

	private Long save(String url) {
		return linkService.create(me.getId(), new LinkCreateRequest(url, null, null, collection.getId())).linkId();
	}

	private void assertNotFound(Runnable action) {
		assertThatThrownBy(action::run)
			.isInstanceOfSatisfying(BusinessException.class, exception ->
				assertThat(exception.getErrorCode()).isEqualTo(LinkErrorCode.LINK_NOT_FOUND));
	}
}
