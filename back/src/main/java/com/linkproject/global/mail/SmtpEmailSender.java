package com.linkproject.global.mail;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.eclipse.angus.mail.smtp.SMTPAddressFailedException;
import org.eclipse.angus.mail.smtp.SMTPSendFailedException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RequiredArgsConstructor
public class SmtpEmailSender implements EmailSender {

	private static final String SENDER_NAME = "LinkDrawer";
	private static final int SMTP_TEMPORARY_ERROR_MIN = 400;
	private static final int SMTP_PERMANENT_ERROR_MIN = 500;
	private static final Pattern SMTP_ERROR_REPLY = Pattern.compile("^([45]\\d{2})\\b");

	private final JavaMailSender mailSender;
	private final String from;

	@Override
	public EmailSendResult send(EmailMessage message) {
		try {
			mailSender.send(toMimeMessage(message));
			return EmailSendResult.accepted();
		} catch (MailException exception) {
			return logged(classify(exception), message, exception);
		} catch (MessagingException | UnsupportedEncodingException exception) {
			return logged(EmailSendStatus.REJECTED, message, exception);
		}
	}

	private MimeMessage toMimeMessage(EmailMessage message) throws MessagingException, UnsupportedEncodingException {
		MimeMessage mimeMessage = mailSender.createMimeMessage();
		MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, message.hasHtml(),
			StandardCharsets.UTF_8.name());
		helper.setFrom(from, SENDER_NAME);
		helper.setTo(message.to());
		helper.setSubject(message.subject());
		if (message.hasHtml()) {
			helper.setText(message.text(), message.html());
		} else {
			helper.setText(message.text());
		}
		return mimeMessage;
	}

	private static EmailSendStatus classify(MailException exception) {
		if (!(exception instanceof MailSendException sendException)) {
			return EmailSendStatus.FAILED;
		}
		Exception[] sendFailures = sendException.getMessageExceptions();
		if (sendFailures.length == 0) {
			return EmailSendStatus.ACCEPTED;
		}
		int errorCode = smtpCode(origin(causes(exception)));
		if (errorCode >= SMTP_PERMANENT_ERROR_MIN) {
			return EmailSendStatus.REJECTED;
		}
		boolean connectionFailed = sendFailures[0] == exception.getCause();
		return connectionFailed || errorCode >= SMTP_TEMPORARY_ERROR_MIN
			? EmailSendStatus.FAILED : EmailSendStatus.UNKNOWN;
	}

	private static EmailSendResult logged(EmailSendStatus status, EmailMessage message, Exception exception) {
		List<Throwable> causes = causes(exception);
		List<String> errors = causes.stream().map(SmtpEmailSender::describe).toList();
		log.warn("메일 발송 오류: 결과={}, 받는 주소={}, 오류={}", status, mask(message.to()), errors);
		if (status == EmailSendStatus.ACCEPTED) {
			return EmailSendResult.accepted();
		}
		Throwable origin = origin(causes);
		int code = smtpCode(origin);
		return new EmailSendResult(status, code > 0 ? code : null, origin.getClass().getSimpleName());
	}

	private static Throwable origin(List<Throwable> causes) {
		return causes.stream().filter(cause -> smtpCode(cause) > 0).findFirst().orElse(causes.getLast());
	}

	private static List<Throwable> causes(Exception exception) {
		List<Throwable> causes = new ArrayList<>();
		causes.add(exception);
		Throwable cause = exception.getCause();
		if (exception instanceof MailSendException sendException && sendException.getMessageExceptions().length > 0) {
			cause = sendException.getMessageExceptions()[0];
		}
		while (cause != null) {
			causes.add(cause);
			cause = cause.getCause();
		}
		return causes;
	}

	private static String describe(Throwable cause) {
		int code = smtpCode(cause);
		String name = cause.getClass().getSimpleName();
		return code > 0 ? name + "(" + code + ")" : name;
	}

	private static int smtpCode(Throwable cause) {
		return switch (cause) {
			case SMTPSendFailedException failed -> failed.getReturnCode();
			case SMTPAddressFailedException failed -> failed.getReturnCode();
			case AuthenticationFailedException failed -> replyCode(failed.getMessage());
			default -> 0;
		};
	}

	private static int replyCode(String reply) {
		Matcher matcher = SMTP_ERROR_REPLY.matcher(String.valueOf(reply));
		return matcher.find() ? Integer.parseInt(matcher.group(1)) : 0;
	}

	private static String mask(String address) {
		int at = address.lastIndexOf('@');
		return at < 1 ? "***" : address.charAt(0) + "***" + address.substring(at);
	}
}
