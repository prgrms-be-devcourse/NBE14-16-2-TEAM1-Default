package com.linkproject.link.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.entity.Color;
import com.linkproject.global.error.BusinessException;
import com.linkproject.global.error.ErrorCode;
import com.linkproject.link.entity.Link;
import com.linkproject.link.exception.LinkErrorCode;
import com.linkproject.link.repository.LinkRepository;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;
import com.linkproject.reminder.entity.Notification;
import com.linkproject.reminder.entity.NotificationLink;
import com.linkproject.reminder.entity.NotificationType;
import com.linkproject.reminder.repository.NotificationLinkRepository;
import com.linkproject.reminder.repository.NotificationRepository;
import com.linkproject.tag.entity.LinkTag;
import com.linkproject.tag.entity.Tag;
import com.linkproject.tag.repository.LinkTagRepository;
import com.linkproject.tag.repository.TagRepository;

import jakarta.persistence.EntityManager;

/** 이슈 #110 완료 조건: 휴지통에 없는 링크는 지워지지 않고, 연결은 함께 지워지며, 태그는 남는다. */
@SpringBootTest
@Transactional
class TrashDeleteServiceTest {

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
	private TagRepository tagRepository;

	@Autowired
	private LinkTagRepository linkTagRepository;

	@Autowired
	private NotificationRepository notificationRepository;

	@Autowired
	private NotificationLinkRepository notificationLinkRepository;

	@Autowired
	private EntityManager entityManager;

	private Member me;
	private Collection study;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "민지"));
		study = collectionRepository.save(Collection.create(me, "개발 공부"));
	}

	@Test
	void 고른_링크와_그_연결만_지우고_태그는_남긴다() {
		Link deleted = saveTrash(me, study);
		Link kept = saveTrash(me, study);
		Tag tag = tagRepository.save(Tag.create(me, "스프링", Color.BLUE));
		connect(deleted, tag);
		connect(kept, tag);

		trashService.delete(me.getId(), List.of(deleted.getId()));

		assertThat(remainingLinkIds()).containsExactly(kept.getId());
		assertThat(linkTagRepository.findAll()).extracting(linkTag -> linkTag.getId().linkId())
			.containsExactly(kept.getId());
		assertThat(notificationLinkRepository.findAll()).extracting(link -> link.getId().linkId())
			.containsExactly(kept.getId());
		assertThat(tagRepository.existsById(tag.getId())).isTrue();
	}

	@Test
	void 하나라도_내_휴지통에_없으면_아무것도_지우지_않는다() {
		Long mine = saveTrash(me, study).getId();
		Long notInTrash = save(me, study).getId();
		Long strangers = saveStrangerTrash();

		for (Long invalid : List.of(notInTrash, strangers, Long.MAX_VALUE)) {
			assertErrorCode(() -> trashService.delete(me.getId(), List.of(mine, invalid)), LinkErrorCode.LINK_NOT_FOUND);
		}
		assertThat(remainingLinkIds()).containsExactlyInAnyOrder(mine, notInTrash, strangers);
	}

	@Test
	void 영구_삭제는_50개까지_된다() {
		List<Long> ids = IntStream.range(0, 50).mapToObj(i -> saveTrash(me, study).getId()).toList();

		trashService.delete(me.getId(), ids);

		assertThat(remainingLinkIds()).isEmpty();
		assertErrorCode(() -> trashService.delete(me.getId(), LongStream.rangeClosed(1, 51).boxed().toList()),
			LinkErrorCode.BULK_LIMIT_EXCEEDED);
	}

	/** 한 번에 지우는 1000개를 넘겨, 나누어 지울 때도 빠지는 링크가 없는지 본다. */
	@Test
	void 비우면_내_휴지통의_링크를_개수_제한_없이_모두_지운다() {
		linkRepository.saveAll(IntStream.range(0, 1001).mapToObj(i -> newTrash(me, study)).toList());
		connect(saveTrash(me, study), tagRepository.save(Tag.create(me, "스프링", Color.BLUE)));
		Long notInTrash = save(me, study).getId();
		Long strangers = saveStrangerTrash();

		trashService.empty(me.getId());

		assertThat(remainingLinkIds()).containsExactlyInAnyOrder(notInTrash, strangers);
		assertThat(linkTagRepository.count()).isZero();
		assertThat(notificationLinkRepository.count()).isZero();
	}

	@Test
	void 휴지통이_비어_있어도_비우기는_성공한다() {
		Long notInTrash = save(me, study).getId();

		trashService.empty(me.getId());

		assertThat(remainingLinkIds()).containsExactly(notInTrash);
	}

	private Link save(Member member, Collection collection) {
		return linkRepository.save(Link.create(member, collection, "https://spring.io/blog", "제목", null));
	}

	private Link saveTrash(Member member, Collection collection) {
		return linkRepository.save(newTrash(member, collection));
	}

	private Long saveStrangerTrash() {
		Member stranger = memberRepository.save(Member.create("other@test.com", "{bcrypt}hash", "남"));
		return saveTrash(stranger, collectionRepository.save(Collection.create(stranger, "남의 서랍"))).getId();
	}

	private Link newTrash(Member member, Collection collection) {
		Link link = Link.create(member, collection, "https://spring.io/blog", "제목", null);
		link.moveToTrash(DELETED_AT);
		return link;
	}

	/** 링크에 태그와 알림을 연결한다. */
	private void connect(Link link, Tag tag) {
		linkTagRepository.save(LinkTag.create(link, tag));
		LocalDate date = LocalDate.of(2026, 12, 1).plusDays(notificationRepository.count());
		Notification notification = notificationRepository.save(
			Notification.create(me, NotificationType.UNREAD_LINK, date));
		notificationLinkRepository.save(NotificationLink.create(notification, link));
	}

	/** DB에 반영한 뒤 다시 읽는다. */
	private List<Long> remainingLinkIds() {
		entityManager.flush();
		entityManager.clear();
		return linkRepository.findAll().stream().map(Link::getId).toList();
	}

	private void assertErrorCode(Runnable action, ErrorCode expected) {
		assertThatThrownBy(action::run)
			.isInstanceOf(BusinessException.class)
			.extracting(exception -> ((BusinessException)exception).getErrorCode())
			.isEqualTo(expected);
	}
}
