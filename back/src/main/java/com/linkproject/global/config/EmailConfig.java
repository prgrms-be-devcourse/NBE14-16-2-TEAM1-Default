package com.linkproject.global.config;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.mail.autoconfigure.MailProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.util.StringUtils;

import com.linkproject.global.mail.EmailSender;
import com.linkproject.global.mail.LoggingEmailSender;
import com.linkproject.global.mail.SmtpEmailSender;

@Configuration
public class EmailConfig {

	@Bean
	@Profile("local | test")
	public EmailSender loggingEmailSender() {
		return new LoggingEmailSender();
	}

	@Bean
	@Profile("prod")
	public EmailSender smtpEmailSender(JavaMailSender mailSender, MailProperties properties,
		@Value("${email.from}") String from) {
		requireAccount(properties, from);
		return new SmtpEmailSender(mailSender, from);
	}

	private static void requireAccount(MailProperties properties, String from) {
		Map<String, String> settings = new LinkedHashMap<>();
		settings.put("MAIL_HOST", properties.getHost());
		settings.put("MAIL_USERNAME", properties.getUsername());
		settings.put("MAIL_PASSWORD", properties.getPassword());
		settings.put("MAIL_FROM", from);
		List<String> missing = settings.entrySet().stream()
			.filter(setting -> !StringUtils.hasText(setting.getValue()))
			.map(Map.Entry::getKey)
			.toList();
		if (!missing.isEmpty()) {
			throw new IllegalStateException("메일 발송에 필요한 환경변수가 없습니다: " + String.join(", ", missing));
		}
	}
}
