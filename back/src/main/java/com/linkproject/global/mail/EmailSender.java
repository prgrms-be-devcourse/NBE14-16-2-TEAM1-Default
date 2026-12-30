package com.linkproject.global.mail;

import org.springframework.scheduling.annotation.Async;

public interface EmailSender {

	EmailSendResult send(EmailMessage message);

	@Async
	default void sendAsync(EmailMessage message) {
		send(message);
	}
}
