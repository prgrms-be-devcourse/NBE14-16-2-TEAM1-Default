package com.linkproject.global.mail;

import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class EmailTemplateRenderer {

	private static final String TEMPLATE_DIRECTORY = "mail/";

	private final ITemplateEngine templateEngine;

	public String render(String templateName, Map<String, Object> variables) {
		return templateEngine.process(TEMPLATE_DIRECTORY + templateName, new Context(Locale.KOREA, variables));
	}
}
