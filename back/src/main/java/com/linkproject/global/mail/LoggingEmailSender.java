package com.linkproject.global.mail;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class LoggingEmailSender implements EmailSender {

	@Override
	public EmailSendResult send(EmailMessage message) {
		log.info("메일을 보내지 않고 로그에 남깁니다.\n받는 주소: {}\n제목: {}\n{}", message.to(), message.subject(), message.text());
		return EmailSendResult.accepted();
	}
}
