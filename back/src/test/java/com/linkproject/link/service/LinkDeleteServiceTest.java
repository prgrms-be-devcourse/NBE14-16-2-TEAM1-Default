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
import com.linkproject.link.entity.Link;
import com.linkproject.link.exception.LinkErrorCode;
import com.linkproject.link.repository.LinkRepository;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

import jakarta.persistence.EntityManager;

/** 이슈 #19 완료 조건: 삭제하면 휴지통으로 옮겨져 상세가 404, 나머지 값은 유지, 같은 URL을 다시 저장할 수 있다. */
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
	void 삭제하면_휴지통으로_옮겨지고_상세_조회가_404다() {
		Long linkId = save("https://spring.io/blog");

		linkService.delete(me.getId(), linkId);

		Link link = reload(linkId);
		assertThat(link.getDeletedAt()).isNotNull();
		assertThat(link.getMemo()).isEqualTo("메모");
		assertThat(link.getCollectionId()).isEqualTo(collection.getId());
		assertNotFound(() -> linkService.getLink(me.getId(), linkId));
	}

	@Test
	void 이미_휴지통에_있는_링크를_삭제하면_404다() {
		Long linkId = save("https://spring.io/blog");
		linkService.delete(me.getId(), linkId);

		assertNotFound(() -> linkService.delete(me.getId(), linkId));
	}

	@Test
	void 삭제한_링크와_같은_URL을_다시_저장할_수_있다() {
		Long deleted = save("https://spring.io/blog");
		linkService.delete(me.getId(), deleted);

		Long saved = save("https://spring.io/blog");

		assertThat(linkService.getLink(me.getId(), saved).url()).isEqualTo("https://spring.io/blog");
	}

	@Test
	void 남의_링크를_삭제하면_404이고_휴지통으로_옮겨지지_않는다() {
		Long linkId = save("https://spring.io/blog");
		Member stranger = memberRepository.save(Member.create("other@test.com", "{bcrypt}hash", "남"));

		assertNotFound(() -> linkService.delete(stranger.getId(), linkId));
		assertThat(reload(linkId).getDeletedAt()).isNull();
	}

	@Test
	void 여러_링크를_한_번에_옮기고_나머지는_그대로_둔다() {
		Long first = save("https://spring.io/blog");
		Long second = save("https://kotlinlang.org");
		Long kept = save("https://docs.oracle.com");

		linkService.moveToTrash(linkRepository.findAllById(List.of(first, second)));

		assertThat(reload(first).getDeletedAt()).isNotNull();
		assertThat(reload(second).getDeletedAt()).isNotNull();
		assertThat(reload(kept).getDeletedAt()).isNull();
	}

	private Long save(String url) {
		return linkService.create(me.getId(), new LinkCreateRequest(url, null, "메모", collection.getId(), null)).linkId();
	}

	/** DB에 반영한 뒤 다시 읽는다. */
	private Link reload(Long linkId) {
		entityManager.flush();
		entityManager.clear();
		return linkRepository.findById(linkId).orElseThrow();
	}

	private void assertNotFound(Runnable action) {
		assertThatThrownBy(action::run)
			.isInstanceOfSatisfying(BusinessException.class, exception ->
				assertThat(exception.getErrorCode()).isEqualTo(LinkErrorCode.LINK_NOT_FOUND));
	}
}
