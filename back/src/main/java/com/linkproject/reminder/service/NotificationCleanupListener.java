package com.linkproject.reminder.service;

import java.util.List;
import java.util.Set;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.link.event.LinksDeletedEvent;
import com.linkproject.link.event.LinksTrashedEvent;
import com.linkproject.reminder.entity.Notification;
import com.linkproject.reminder.entity.NotificationType;
import com.linkproject.reminder.repository.NotificationLinkRepository;
import com.linkproject.reminder.repository.NotificationRepository;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class NotificationCleanupListener {

	private static final Set<NotificationType> DELETED_WHEN_EMPTY =
		Set.of(NotificationType.UNREAD_LINK, NotificationType.REMIND);

	private final NotificationRepository notificationRepository;
	private final NotificationLinkRepository notificationLinkRepository;

	@EventListener
	@Transactional(propagation = Propagation.MANDATORY)
	public void onLinksTrashed(LinksTrashedEvent event) {
		List<Long> notificationIds = notificationRepository.findAllByLinkIdsForUpdate(event.linkIds()).stream()
			.map(Notification::getId)
			.toList();
		if (notificationIds.isEmpty()) {
			return;
		}
		notificationLinkRepository.deleteByLinkIds(event.linkIds());
		notificationRepository.deleteEmpty(notificationIds, DELETED_WHEN_EMPTY);
	}

	/** 휴지통으로 옮길 때 이미 정리했지만, 남은 연결이 있으면 링크를 지울 수 없으므로 한 번 더 지운다. */
	@EventListener
	@Transactional(propagation = Propagation.MANDATORY)
	public void onLinksDeleted(LinksDeletedEvent event) {
		notificationLinkRepository.deleteByLinkIds(event.linkIds());
	}
}
