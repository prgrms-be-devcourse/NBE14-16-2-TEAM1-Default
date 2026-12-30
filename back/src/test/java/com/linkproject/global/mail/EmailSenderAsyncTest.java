package com.linkproject.global.mail;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.task.TaskExecutionAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import com.linkproject.global.config.AsyncConfig;

class EmailSenderAsyncTest {

	private static final EmailMessage MESSAGE = new EmailMessage("user@example.com", "제목", "본문");

	private final CompletableFuture<String> sendingThread = new CompletableFuture<>();
	private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
		.withConfiguration(AutoConfigurations.of(TaskExecutionAutoConfiguration.class))
		.withUserConfiguration(AsyncConfig.class)
		.withBean(EmailSender.class, () -> new ThreadRecordingEmailSender(sendingThread));

	@Test
	void sendAsync는_비동기_작업_풀의_스레드에서_보낸다() {
		contextRunner.run(context -> {
			context.getBean(EmailSender.class).sendAsync(MESSAGE);

			assertThat(sendingThread.get(5, TimeUnit.SECONDS)).startsWith("task-");
		});
	}

	@Test
	void send는_호출한_스레드에서_보낸다() {
		contextRunner.run(context -> {
			context.getBean(EmailSender.class).send(MESSAGE);

			assertThat(sendingThread).isCompletedWithValue(Thread.currentThread().getName());
		});
	}

	static class ThreadRecordingEmailSender implements EmailSender {

		private final CompletableFuture<String> sendingThread;

		ThreadRecordingEmailSender(CompletableFuture<String> sendingThread) {
			this.sendingThread = sendingThread;
		}

		@Override
		public EmailSendResult send(EmailMessage message) {
			sendingThread.complete(Thread.currentThread().getName());
			return EmailSendResult.accepted();
		}
	}
}
