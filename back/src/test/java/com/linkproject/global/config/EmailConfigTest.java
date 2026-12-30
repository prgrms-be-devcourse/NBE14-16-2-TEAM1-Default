package com.linkproject.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.mail.autoconfigure.MailSenderAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import com.linkproject.global.mail.EmailSender;
import com.linkproject.global.mail.LoggingEmailSender;
import com.linkproject.global.mail.SmtpEmailSender;

class EmailConfigTest {

	private static final String[] ACCOUNT = {
		"MAIL_HOST=smtp.example.com",
		"MAIL_USERNAME=account",
		"MAIL_PASSWORD=mail-password",
		"MAIL_FROM=no-reply@example.com"
	};

	private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
		.withInitializer(new ConfigDataApplicationContextInitializer())
		.withConfiguration(AutoConfigurations.of(MailSenderAutoConfiguration.class))
		.withUserConfiguration(EmailConfig.class);

	@ParameterizedTest
	@ValueSource(strings = {"local", "test"})
	void local과_test는_메일_계정_없이_로그_출력_구현을_쓴다(String profile) {
		contextRunner.withPropertyValues("spring.profiles.active=" + profile)
			.run(context -> assertThat(context.getBean(EmailSender.class)).isInstanceOf(LoggingEmailSender.class));
	}

	@Test
	void prod는_SMTP_구현을_쓰고_제한_시간과_암호화를_적용한다() {
		contextRunner.withPropertyValues("spring.profiles.active=prod").withPropertyValues(ACCOUNT)
			.run(context -> {
				assertThat(context.getBean(EmailSender.class)).isInstanceOf(SmtpEmailSender.class);
				assertThat(context.getBean(JavaMailSenderImpl.class).getJavaMailProperties())
					.containsEntry("mail.smtp.connectiontimeout", "5000")
					.containsEntry("mail.smtp.timeout", "3000")
					.containsEntry("mail.smtp.writetimeout", "5000")
					.containsEntry("mail.smtp.starttls.required", "true");
			});
	}

	@ParameterizedTest
	@ValueSource(strings = {"MAIL_HOST", "MAIL_USERNAME", "MAIL_PASSWORD", "MAIL_FROM"})
	void prod에서_메일_계정_설정이_하나라도_없으면_서버가_뜨지_않는다(String missing) {
		String[] settings = Stream.of(ACCOUNT)
			.map(setting -> setting.startsWith(missing + "=") ? missing + "=" : setting)
			.toArray(String[]::new);

		contextRunner.withPropertyValues("spring.profiles.active=prod").withPropertyValues(settings)
			.run(context -> assertThat(context).getFailure()
				.rootCause()
				.isInstanceOf(IllegalStateException.class)
				.hasMessageEndingWith(": " + missing));
	}
}
