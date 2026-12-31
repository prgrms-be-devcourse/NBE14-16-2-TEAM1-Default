package com.linkproject.reminder.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.link.entity.Link;
import com.linkproject.link.repository.LinkRepository;
import com.linkproject.link.service.LinkService;
import com.linkproject.link.service.TrashService;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;
import com.linkproject.reminder.entity.Notification;
import com.linkproject.reminder.entity.NotificationLink;
import com.linkproject.reminder.entity.NotificationType;
import com.linkproject.reminder.repository.NotificationLinkRepository;
import com.linkproject.reminder.repository.NotificationRepository;

import jakarta.persistence.EntityManager;

@SpringBootTest
@Transactional
class NotificationCleanupTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 29);

	@Autowired
	private LinkService linkService;

	@Autowired
	private TrashService trashService;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private LinkRepository linkRepository;

	@Autowired
	private NotificationRepository notificationRepository;

	@Autowired
	private NotificationLinkRepository notificationLinkRepository;

	@Autowired
	private EntityManager entityManager;

	private Member me;
	private Collection collection;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "세찬"));
		collection = collectionRepository.save(Collection.createDefault(me));
	}

	@Test
	void 버린_링크만_알림에서_빠지고_남은_링크가_있으면_알림은_남는다() {
		Link trashed = saveLink();
		Link kept = saveLink();
		Notification notification = notify(NotificationType.UNREAD_LINK, trashed, kept);

		linkService.delete(me.getId(), trashed.getId());

		assertThat(notifications()).containsExactly(notification.getId());
		assertThat(linkIds()).containsExactly(kept.getId());
	}

	@Test
	void 남은_링크가_없는_미열람과_리마인드_알림은_지워진다() {
		Link first = saveLink();
		Link second = saveLink();
		notify(NotificationType.UNREAD_LINK, first, second);
		notify(NotificationType.REMIND, first);

		linkService.bulkDelete(me.getId(), List.of(first.getId(), second.getId()));

		assertThat(notifications()).isEmpty();
		assertThat(linkIds()).isEmpty();
	}

	@Test
	void 브리핑_알림은_링크가_모두_빠져도_남는다() {
		Link link = saveLink();
		Notification briefing = notify(NotificationType.BRIEFING, link);

		linkService.delete(me.getId(), link.getId());

		assertThat(notifications()).containsExactly(briefing.getId());
		assertThat(linkIds()).isEmpty();
	}

	@Test
	void 링크를_복구해도_알림은_되살아나지_않는다() {
		Link link = saveLink();
		notify(NotificationType.UNREAD_LINK, link);
		linkService.delete(me.getId(), link.getId());

		trashService.restore(me.getId(), List.of(link.getId()));

		assertThat(notifications()).isEmpty();
		assertThat(linkIds()).isEmpty();
	}

	@Test
	void 회원과_종류와_날짜가_같은_알림은_하나만_저장된다() {
		notify(NotificationType.UNREAD_LINK, saveLink());

		assertThatThrownBy(() -> notificationRepository.saveAndFlush(
			Notification.create(me, NotificationType.UNREAD_LINK, TODAY)))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	private Link saveLink() {
		return linkRepository.save(Link.create(me, collection, "https://spring.io/blog", null, null));
	}

	private Notification notify(NotificationType type, Link... links) {
		Notification notification = notificationRepository.save(Notification.create(me, type, TODAY));
		for (Link link : links) {
			notificationLinkRepository.save(NotificationLink.create(notification, link));
		}
		entityManager.flush();
		entityManager.clear();
		return notification;
	}

	private List<Long> notifications() {
		entityManager.flush();
		entityManager.clear();
		return notificationRepository.findAll().stream().map(Notification::getId).toList();
	}

	private List<Long> linkIds() {
		return notificationLinkRepository.findAll().stream().map(link -> link.getId().linkId()).toList();
	}
}
