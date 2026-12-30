package com.linkproject.link.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.exception.CollectionErrorCode;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.global.error.ErrorCode;
import com.linkproject.link.dto.LinkUpdateRequest;
import com.linkproject.link.entity.Link;
import com.linkproject.link.exception.LinkErrorCode;
import com.linkproject.link.repository.LinkRepository;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

import jakarta.persistence.EntityManager;

/** 이슈 #22 완료 조건: 내 서랍으로만 옮기고, 가득 차면 40932, 같은 서랍이면 성공, 이동해도 수정일은 그대로다. */
@SpringBootTest
@Transactional
class LinkMoveServiceTest {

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
	private Collection from;
	private Collection to;
	private Long linkId;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "민지"));
		from = collectionRepository.save(Collection.create(me, "개발 공부"));
		to = collectionRepository.save(Collection.create(me, "나중에 읽기"));
		linkId = linkRepository.save(Link.create(me, from, "https://spring.io/blog", "제목", null)).getId();
	}

	@Test
	void 다른_서랍으로_옮겨도_수정일은_그대로다() {
		LocalDateTime before = reload().getUpdatedAt();

		move(to.getId());

		Link link = reload();
		assertThat(link.getCollectionId()).isEqualTo(to.getId());
		assertThat(link.getUpdatedAt()).isEqualTo(before);
	}

	@Test
	void 옮길_서랍이_가득_차면_개수_제한_에러다() {
		fill(to, 100);

		assertErrorCode(() -> move(to.getId()), LinkErrorCode.LINK_LIMIT_EXCEEDED);
		assertThat(reload().getCollectionId()).isEqualTo(from.getId());
	}

	@Test
	void 지금_서랍이_가득_차_있어도_같은_서랍을_보내면_성공한다() {
		fill(from, 99);

		move(from.getId());

		assertThat(reload().getCollectionId()).isEqualTo(from.getId());
	}

	@Test
	void 남의_서랍으로는_옮길_수_없다() {
		Member stranger = memberRepository.save(Member.create("other@test.com", "{bcrypt}hash", "남"));
		Collection others = collectionRepository.save(Collection.create(stranger, "남의 서랍"));

		assertErrorCode(() -> move(others.getId()), CollectionErrorCode.COLLECTION_NOT_FOUND);
		assertThat(reload().getCollectionId()).isEqualTo(from.getId());
	}

	private void move(Long collectionId) {
		linkService.update(me.getId(), linkId, new LinkUpdateRequest(null, null, null, collectionId, null, null));
	}

	private void fill(Collection target, int count) {
		linkRepository.saveAll(IntStream.range(0, count)
			.mapToObj(i -> Link.create(me, target, "https://example.com/" + i, null, null)).toList());
	}

	/** DB에 반영한 뒤 다시 읽는다. */
	private Link reload() {
		entityManager.flush();
		entityManager.clear();
		return linkRepository.findById(linkId).orElseThrow();
	}

	private void assertErrorCode(Runnable action, ErrorCode expected) {
		assertThatThrownBy(action::run)
			.isInstanceOf(BusinessException.class)
			.extracting(exception -> ((BusinessException)exception).getErrorCode())
			.isEqualTo(expected);
	}
}
