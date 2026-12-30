package com.linkproject.reminder.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.linkproject.reminder.entity.Notification;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
}
