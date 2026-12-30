package com.linkproject.reminder.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;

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
}
