package com.linkproject.global.mail;

import org.springframework.util.StringUtils;

public record EmailMessage(String to, String subject, String text, String html) {

	public EmailMessage {
		requireText(to, "받는 주소");
		requireText(subject, "제목");
		requireText(text, "글자 본문");
	}

	public EmailMessage(String to, String subject, String text) {
		this(to, subject, text, null);
	}

	public boolean hasHtml() {
		return StringUtils.hasText(html);
	}

	@Override
	public String toString() {
		return "EmailMessage[subject=" + subject + "]";
	}

	private static void requireText(String value, String name) {
		if (!StringUtils.hasText(value)) {
			throw new IllegalArgumentException("메일의 " + name + "이(가) 비어 있습니다.");
		}
	}
}
