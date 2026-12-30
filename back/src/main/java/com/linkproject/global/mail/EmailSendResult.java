package com.linkproject.global.mail;

public record EmailSendResult(EmailSendStatus status, Integer code, String reason) {

	public static EmailSendResult accepted() {
		return new EmailSendResult(EmailSendStatus.ACCEPTED, null, null);
	}
}
