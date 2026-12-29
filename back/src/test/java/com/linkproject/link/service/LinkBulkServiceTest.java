package com.linkproject.link.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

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
import com.linkproject.link.entity.Link;
import com.linkproject.link.exception.LinkErrorCode;
import com.linkproject.link.repository.LinkRepository;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

import jakarta.persistence.EntityManager;

/** 이슈 #25 완료 조건: 여러 링크를 한 번에 옮기거나 지우고, 하나라도 실패하면 아무것도 바뀌지 않는다. */
@SpringBootTest
@Transactional
class LinkBulkServiceTest {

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
	private Long first;
	private Long second;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "민지"));
		from = collectionRepository.save(Collection.create(me, "개발 공부"));
		to = collectionRepository.save(Collection.create(me, "나중에 읽기"));
		first = save(from);
		second = save(from);
	}

	@Test
	void 여러_링크를_한_서랍으로_옮긴다() {
		linkService.bulkMove(me.getId(), List.of(first, second), to.getId());

		assertThat(reload(first).getCollectionId()).isEqualTo(to.getId());
		assertThat(reload(second).getCollectionId()).isEqualTo(to.getId());
	}

	@Test
	void 이미_그_서랍에_있는_링크는_개수에_새로_세지_않는다() {
		fill(to, 98);
		Long already = save(to);

		linkService.bulkMove(me.getId(), List.of(already, first), to.getId());

		entityManager.flush();
		assertThat(linkRepository.countActiveByCollectionId(to.getId())).isEqualTo(100);
	}

	@Test
	void 옮길_서랍이_넘치면_아무것도_옮기지_않는다() {
		fill(to, 99);

		assertErrorCode(() -> linkService.bulkMove(me.getId(), List.of(first, second), to.getId()),
			LinkErrorCode.LINK_LIMIT_EXCEEDED);
		assertThat(reload(first).getCollectionId()).isEqualTo(from.getId());
	}

	@Test
	void 남의_서랍으로는_옮길_수_없다() {
		Collection others = saveStrangerCollection();

		assertErrorCode(() -> linkService.bulkMove(me.getId(), List.of(first), others.getId()),
			CollectionErrorCode.COLLECTION_NOT_FOUND);
	}

	@Test
	void 여러_링크를_휴지통으로_옮긴다() {
		linkService.bulkDelete(me.getId(), List.of(first, second));

		assertThat(reload(first).getDeletedAt()).isNotNull();
		assertThat(reload(second).getDeletedAt()).isNotNull();
	}

	@Test
	void 하나라도_내_링크가_아니면_아무것도_바뀌지_않는다() {
		Collection others = saveStrangerCollection();
		Long strangers = linkRepository.save(newLink(others)).getId();
		Long inTrash = save(from);
		linkService.delete(me.getId(), inTrash);

		for (Long invalid : List.of(strangers, inTrash, Long.MAX_VALUE)) {
			List<Long> linkIds = List.of(first, invalid);
			assertErrorCode(() -> linkService.bulkMove(me.getId(), linkIds, to.getId()), LinkErrorCode.LINK_NOT_FOUND);
			assertErrorCode(() -> linkService.bulkDelete(me.getId(), linkIds), LinkErrorCode.LINK_NOT_FOUND);
		}
		assertThat(reload(first).getCollectionId()).isEqualTo(from.getId());
		assertThat(reload(first).getDeletedAt()).isNull();
	}

	@Test
	void 한_번에_50개까지만_처리한다() {
		List<Long> fifty = IntStream.range(0, 50).mapToObj(i -> save(from)).toList();
		List<Long> tooMany = LongStream.rangeClosed(1, 51).boxed().toList();

		linkService.bulkMove(me.getId(), fifty, to.getId());

		assertThat(reload(fifty.getLast()).getCollectionId()).isEqualTo(to.getId());
		assertErrorCode(() -> linkService.bulkMove(me.getId(), tooMany, to.getId()),
			LinkErrorCode.BULK_LIMIT_EXCEEDED);
		assertErrorCode(() -> linkService.bulkDelete(me.getId(), tooMany), LinkErrorCode.BULK_LIMIT_EXCEEDED);
	}

	private Long save(Collection collection) {
		return linkRepository.save(newLink(collection)).getId();
	}

	private void fill(Collection collection, int count) {
		linkRepository.saveAll(IntStream.range(0, count).mapToObj(i -> newLink(collection)).toList());
	}

	private Link newLink(Collection collection) {
		return Link.create(collection.getMember(), collection, "https://spring.io/blog", "제목", null);
	}

	private Collection saveStrangerCollection() {
		Member stranger = memberRepository.save(Member.create("other@test.com", "{bcrypt}hash", "남"));
		return collectionRepository.save(Collection.create(stranger, "남의 서랍"));
	}

	/** DB에 반영한 뒤 다시 읽는다. */
	private Link reload(Long linkId) {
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
