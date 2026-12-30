package com.linkproject.reminder.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import java.time.LocalDate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.link.entity.Link;
import com.linkproject.link.repository.LinkRepository;
import com.linkproject.link.service.LinkService;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;
import com.linkproject.reminder.entity.Notification;
import com.linkproject.reminder.entity.NotificationLink;
import com.linkproject.reminder.entity.NotificationType;
import com.linkproject.reminder.repository.NotificationLinkRepository;
import com.linkproject.reminder.repository.NotificationRepository;

@SpringBootTest
class NotificationCleanupTransactionTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 29);

	@Autowired
	private LinkService linkService;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private LinkRepository linkRepository;

	@MockitoSpyBean
	private NotificationRepository notificationRepository;

	@Autowired
	private NotificationLinkRepository notificationLinkRepository;

	private Member me;
	private Collection collection;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "세찬"));
		collection = collectionRepository.save(Collection.createDefault(me));
	}

	@AfterEach
	void tearDown() {
		notificationLinkRepository.deleteAllInBatch();
		notificationRepository.deleteAllInBatch();
		linkRepository.deleteAllInBatch();
		collectionRepository.deleteAllInBatch();
		memberRepository.deleteAllInBatch();
	}

	@Test
	void 알림_정리가_실패하면_링크도_버려지지_않는다() {
		Link link = saveLink();
		notify(link);
		doThrow(new IllegalStateException("알림 정리 실패")).when(notificationRepository).deleteEmpty(any(), any());

		assertThatThrownBy(() -> linkService.delete(me.getId(), link.getId()))
			.isInstanceOf(IllegalStateException.class);

		assertThat(linkRepository.findById(link.getId()).orElseThrow().getDeletedAt()).isNull();
		assertThat(notificationLinkRepository.count()).isEqualTo(1);
		assertThat(notificationRepository.count()).isEqualTo(1);
	}

	private Link saveLink() {
		return linkRepository.save(Link.create(me, collection, "https://spring.io/blog", null, null));
	}

	private void notify(Link... links) {
		Notification notification = notificationRepository.save(
			Notification.create(me, NotificationType.UNREAD_LINK, TODAY));
		for (Link link : links) {
			notificationLinkRepository.save(NotificationLink.create(notification, link));
		}
	}
}
