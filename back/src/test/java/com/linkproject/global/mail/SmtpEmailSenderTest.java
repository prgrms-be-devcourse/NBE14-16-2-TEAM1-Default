package com.linkproject.global.mail;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import com.linkproject.global.mail.FakeSmtpServer.Behavior;

import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

@ExtendWith(OutputCaptureExtension.class)
class SmtpEmailSenderTest {

	private static final String TIMEOUT_MILLIS = "500";
	private static final EmailMessage MESSAGE = new EmailMessage("user@example.com", "제목", "인증번호 K7M2QX");

	@ParameterizedTest
	@CsvSource({
		"ACCEPT, ACCEPTED, , ",
		"NO_REPLY_TO_QUIT, ACCEPTED, , ",
		"NO_GREETING, FAILED, , SocketTimeoutException",
		"REJECT_LOGIN, FAILED, 535, AuthenticationFailedException",
		"REJECT_LOGIN_TEMPORARILY, FAILED, 454, AuthenticationFailedException",
		"REJECT_RECIPIENT, REJECTED, 550, SMTPAddressFailedException",
		"REJECT_RECIPIENT_TEMPORARILY, FAILED, 452, SMTPAddressFailedException",
		"REJECT_BODY, REJECTED, 554, SMTPSendFailedException",
		"REJECT_BODY_TEMPORARILY, FAILED, 451, SMTPSendFailedException",
		"NO_REPLY_TO_BODY, UNKNOWN, , SocketTimeoutException",
		"DISCONNECT_AFTER_BODY, UNKNOWN, , SMTPSendFailedException"
	})
	void 메일_서버의_응답에_따라_상태와_코드와_사유를_돌려준다(Behavior behavior, EmailSendStatus status, Integer code,
		String reason) throws Exception {
		try (FakeSmtpServer server = new FakeSmtpServer(behavior)) {
			assertThat(sender(server.port()).send(MESSAGE)).isEqualTo(new EmailSendResult(status, code, reason));
		}
	}

	@Test
	void 메일_서버에_연결하지_못하면_실패다() throws Exception {
		FakeSmtpServer server = new FakeSmtpServer(Behavior.ACCEPT);
		int closedPort = server.port();
		server.close();

		assertThat(sender(closedPort).send(MESSAGE).status()).isEqualTo(EmailSendStatus.FAILED);
	}

	@Test
	void 암호화를_지원하지_않는_메일_서버에는_보내지_않고_실패를_돌려준다() throws Exception {
		try (FakeSmtpServer server = new FakeSmtpServer(Behavior.ACCEPT)) {
			JavaMailSenderImpl mailSender = mailSender(server.port());
			mailSender.getJavaMailProperties().put("mail.smtp.starttls.enable", "true");
			mailSender.getJavaMailProperties().put("mail.smtp.starttls.required", "true");

			assertThat(new SmtpEmailSender(mailSender, "no-reply@example.com").send(MESSAGE).status())
				.isEqualTo(EmailSendStatus.FAILED);
			assertThat(server.receivedMails()).isEmpty();
		}
	}

	@Test
	void 받는_주소의_형식이_틀리면_보내지_않고_거절을_돌려준다() throws Exception {
		try (FakeSmtpServer server = new FakeSmtpServer(Behavior.ACCEPT)) {
			EmailMessage message = new EmailMessage("user@@example.com", "제목", "본문");

			assertThat(sender(server.port()).send(message))
				.isEqualTo(new EmailSendResult(EmailSendStatus.REJECTED, null, "AddressException"));
			assertThat(server.receivedMails()).isEmpty();
		}
	}

	@Test
	void HTML이_있으면_글자_본문과_함께_보낸다() throws Exception {
		try (FakeSmtpServer server = new FakeSmtpServer(Behavior.ACCEPT)) {
			sender(server.port()).send(new EmailMessage("user@example.com", "제목", "글자 본문", "<p>꾸민 본문</p>"));

			MimeMessage received = parse(server.receivedMails().getFirst());
			InternetAddress from = (InternetAddress)received.getFrom()[0];
			assertThat(from.getPersonal()).isEqualTo("LinkDrawer");
			assertThat(from.getAddress()).isEqualTo("no-reply@example.com");
			assertThat(received.getSubject()).isEqualTo("제목");
			assertThat(decoded(received, "text/plain")).isEqualTo("글자 본문");
			assertThat(decoded(received, "text/html")).isEqualTo("<p>꾸민 본문</p>");
		}
	}

	@ParameterizedTest
	@CsvSource({
		"REJECT_LOGIN, AuthenticationFailedException(535)",
		"REJECT_LOGIN_TEMPORARILY, AuthenticationFailedException(454)",
		"REJECT_RECIPIENT, 550",
		"NO_REPLY_TO_BODY, SocketTimeoutException"
	})
	void 실패_로그에는_원인과_가린_주소만_남긴다(Behavior behavior, String reason, CapturedOutput output) throws Exception {
		try (FakeSmtpServer server = new FakeSmtpServer(behavior)) {
			sender(server.port()).send(MESSAGE);
		}

		assertThat(output).contains("u***@example.com", reason)
			.doesNotContain("user@example.com", "K7M2QX");
	}

	@Test
	void 주소_형식이_틀려도_로그에_전체_주소를_남기지_않는다(CapturedOutput output) {
		sender(1).send(new EmailMessage("user@@example.com", "제목", "본문"));

		assertThat(output).contains("AddressException").doesNotContain("user@");
	}

	private static SmtpEmailSender sender(int port) {
		return new SmtpEmailSender(mailSender(port), "no-reply@example.com");
	}

	private static JavaMailSenderImpl mailSender(int port) {
		JavaMailSenderImpl mailSender = new JavaMailSenderImpl();
		mailSender.setHost("127.0.0.1");
		mailSender.setPort(port);
		mailSender.setUsername("account");
		mailSender.setPassword("password");
		mailSender.getJavaMailProperties().put("mail.smtp.auth", "true");
		mailSender.getJavaMailProperties().put("mail.smtp.connectiontimeout", TIMEOUT_MILLIS);
		mailSender.getJavaMailProperties().put("mail.smtp.timeout", TIMEOUT_MILLIS);
		return mailSender;
	}

	private static MimeMessage parse(String mail) throws Exception {
		return new MimeMessage((Session)null, new ByteArrayInputStream(mail.getBytes(StandardCharsets.UTF_8)));
	}

	private static String decoded(Part part, String mimeType) throws Exception {
		if (part.isMimeType(mimeType)) {
			return ((String)part.getContent()).strip();
		}
		if (part.getContent() instanceof Multipart multipart) {
			for (int index = 0; index < multipart.getCount(); index++) {
				String found = decoded(multipart.getBodyPart(index), mimeType);
				if (found != null) {
					return found;
				}
			}
		}
		return null;
	}
}
