package com.linkproject.reminder.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.linkproject.reminder.entity.NotificationLink;

public interface NotificationLinkRepository extends JpaRepository<NotificationLink, NotificationLink.Id> {
}
