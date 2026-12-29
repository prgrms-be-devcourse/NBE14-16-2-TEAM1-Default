package com.linkproject.link.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.global.error.ErrorCode;
import com.linkproject.global.response.PageResponse;
import com.linkproject.link.dto.LinkIdsRequest;
import com.linkproject.link.dto.TrashLinkResponse;
import com.linkproject.link.entity.Link;
import com.linkproject.link.exception.LinkErrorCode;
import com.linkproject.link.repository.LinkRepository;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

import jakarta.persistence.EntityManager;

/** 이슈 #109 완료 조건: 최근 삭제순으로 보여 주고, 여러 서랍을 한 번에 복구해도 제한을 넘지 않으며, 하나라도 실패하면 전체 취소한다. */
@SpringBootTest
@Transactional
class TrashServiceTest {

	private static final LocalDateTime DELETED_AT = LocalDateTime.of(2026, 12, 24, 9, 0);

	@Autowired
	private TrashService trashService;

	@Autowired
	private LinkRepository linkRepository;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private EntityManager entityManager;

	private Member me;
	private Collection study;
	private Collection later;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "민지"));
		study = collectionRepository.save(Collection.create(me, "개발 공부"));
		later = collectionRepository.save(Collection.create(me, "나중에 읽기"));
	}

	@Test
	void 내_휴지통만_최근_삭제순으로_보여_준다() {
		Long old = saveTrash(study, DELETED_AT);
		Long recent = saveTrash(later, DELETED_AT.plusDays(1));
		Long recentSameTime = saveTrash(later, DELETED_AT.plusDays(1));
		save(study);
		saveStrangerTrash();

		PageResponse<TrashLinkResponse> page = trashService.getTrashLinks(me.getId(), PageRequest.of(0, 2));

		assertThat(page.items()).extracting(TrashLinkResponse::linkId).containsExactly(recentSameTime, recent);
		assertThat(page.totalElements()).isEqualTo(3);
		TrashLinkResponse last = trashService.getTrashLinks(me.getId(), PageRequest.of(1, 2)).items().getFirst();
		assertThat(last.linkId()).isEqualTo(old);
		assertThat(last.collectionName()).isEqualTo("개발 공부");
		assertThat(last.autoDeleteAt()).isEqualTo(DELETED_AT.plusDays(30));
	}

	@Test
	void 여러_서랍의_링크를_원래_서랍으로_복구한다() {
		Long first = saveTrash(study, DELETED_AT);
		Long second = saveTrash(later, DELETED_AT);

		trashService.restore(me.getId(), List.of(first, second));

		assertThat(reload(first).getDeletedAt()).isNull();
		assertThat(reload(first).getCollectionId()).isEqualTo(study.getId());
		assertThat(reload(second).getDeletedAt()).isNull();
		assertThat(reload(second).getCollectionId()).isEqualTo(later.getId());
	}

	@Test
	void 서랍이_딱_100개가_되면_복구한다() {
		fill(study, 98);
		Long first = saveTrash(study, DELETED_AT);
		Long second = saveTrash(study, DELETED_AT);

		trashService.restore(me.getId(), List.of(first, second));

		entityManager.flush();
		assertThat(linkRepository.countActiveByCollectionId(study.getId())).isEqualTo(100);
	}

	@Test
	void 서랍_하나라도_넘치면_아무것도_복구하지_않는다() {
		fill(later, 99);
		Long fits = saveTrash(study, DELETED_AT);
		Long first = saveTrash(later, DELETED_AT);
		Long second = saveTrash(later, DELETED_AT);

		assertErrorCode(() -> trashService.restore(me.getId(), List.of(fits, first, second)),
			LinkErrorCode.LINK_LIMIT_EXCEEDED);
		assertThat(reload(fits).getDeletedAt()).isNotNull();
		assertThat(reload(first).getDeletedAt()).isNotNull();
	}

	@Test
	void 하나라도_내_휴지통에_없으면_아무것도_복구하지_않는다() {
		Long mine = saveTrash(study, DELETED_AT);
		Long notInTrash = save(study);
		Long strangers = saveStrangerTrash();

		for (Long invalid : List.of(notInTrash, strangers, Long.MAX_VALUE)) {
			assertErrorCode(() -> trashService.restore(me.getId(), List.of(mine, invalid)),
				LinkErrorCode.LINK_NOT_FOUND);
		}
		assertThat(reload(mine).getDeletedAt()).isNotNull();
	}

	@Test
	void 중복을_빼고_50개를_넘으면_에러다() {
		List<Long> ids = IntStream.range(0, 50).mapToObj(i -> saveTrash(study, DELETED_AT)).toList();
		List<Long> withDuplicate = Stream.concat(ids.stream(), Stream.of(ids.getFirst())).toList();
		List<Long> tooMany = LongStream.rangeClosed(1, 51).boxed().toList();

		trashService.restore(me.getId(), new LinkIdsRequest(withDuplicate).linkIds());

		assertThat(reload(ids.getLast()).getDeletedAt()).isNull();
		assertErrorCode(() -> trashService.restore(me.getId(), tooMany), LinkErrorCode.BULK_LIMIT_EXCEEDED);
	}

	private Long save(Collection collection) {
		return linkRepository.save(newLink(me, collection)).getId();
	}

	private Long saveTrash(Collection collection, LocalDateTime deletedAt) {
		return saveTrash(me, collection, deletedAt);
	}

	private Long saveTrash(Member member, Collection collection, LocalDateTime deletedAt) {
		Link link = newLink(member, collection);
		link.moveToTrash(deletedAt);
		return linkRepository.save(link).getId();
	}

	private Long saveStrangerTrash() {
		Member stranger = memberRepository.save(Member.create("other@test.com", "{bcrypt}hash", "남"));
		Collection others = collectionRepository.save(Collection.create(stranger, "남의 서랍"));
		return saveTrash(stranger, others, DELETED_AT);
	}

	private void fill(Collection collection, int count) {
		linkRepository.saveAll(IntStream.range(0, count).mapToObj(i -> newLink(me, collection)).toList());
	}

	private Link newLink(Member member, Collection collection) {
		return Link.create(member, collection, "https://spring.io/blog", "제목", null);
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
