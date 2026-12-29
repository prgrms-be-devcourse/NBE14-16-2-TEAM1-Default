package com.linkproject.global.mail;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;

class FakeSmtpServer implements AutoCloseable {

	enum Behavior {
		ACCEPT,
		NO_GREETING,
		REJECT_LOGIN,
		REJECT_LOGIN_TEMPORARILY,
		REJECT_RECIPIENT,
		REJECT_RECIPIENT_TEMPORARILY,
		REJECT_BODY,
		REJECT_BODY_TEMPORARILY,
		NO_REPLY_TO_BODY,
		DISCONNECT_AFTER_BODY,
		NO_REPLY_TO_QUIT
	}

	private final ServerSocket serverSocket;
	private final Behavior behavior;
	private final List<String> receivedMails = new CopyOnWriteArrayList<>();
	private final CountDownLatch closed = new CountDownLatch(1);

	FakeSmtpServer(Behavior behavior) throws IOException {
		this.behavior = behavior;
		this.serverSocket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
		Thread.ofVirtual().start(this::serve);
	}

	int port() {
		return serverSocket.getLocalPort();
	}

	List<String> receivedMails() {
		return receivedMails;
	}

	@Override
	public void close() throws IOException {
		closed.countDown();
		serverSocket.close();
	}

	private void serve() {
		try (Socket socket = serverSocket.accept()) {
			BufferedReader reader = new BufferedReader(
				new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
			OutputStream output = socket.getOutputStream();
			if (behavior == Behavior.NO_GREETING) {
				closed.await();
			}
			reply(output, "220 ready");
			String line = reader.readLine();
			while (line != null && handle(line, reader, output)) {
				line = reader.readLine();
			}
		} catch (IOException | InterruptedException exception) {
			closed.countDown();
		}
	}

	private boolean handle(String line, BufferedReader reader, OutputStream output)
		throws IOException, InterruptedException {
		String command = line.split(" ")[0].toUpperCase();
		switch (command) {
			case "EHLO" -> reply(output, "250-fake\r\n250 AUTH PLAIN LOGIN");
			case "AUTH" -> reply(output, switch (behavior) {
				case REJECT_LOGIN -> "535 bad credentials";
				case REJECT_LOGIN_TEMPORARILY -> "454 too many login attempts";
				default -> "235 ok";
			});
			case "RCPT" -> reply(output, switch (behavior) {
				case REJECT_RECIPIENT -> "550 no such user";
				case REJECT_RECIPIENT_TEMPORARILY -> "452 mailbox full";
				default -> "250 ok";
			});
			case "DATA" -> {
				reply(output, "354 go ahead");
				return receiveBody(reader, output);
			}
			case "QUIT" -> {
				if (behavior == Behavior.NO_REPLY_TO_QUIT) {
					closed.await();
				}
				reply(output, "221 bye");
				return false;
			}
			default -> reply(output, "250 ok");
		}
		return true;
	}

	private boolean receiveBody(BufferedReader reader, OutputStream output) throws IOException, InterruptedException {
		StringBuilder mail = new StringBuilder();
		String line = reader.readLine();
		while (line != null && !line.equals(".")) {
			mail.append(line).append("\r\n");
			line = reader.readLine();
		}
		if (behavior == Behavior.REJECT_BODY || behavior == Behavior.REJECT_BODY_TEMPORARILY) {
			reply(output, behavior == Behavior.REJECT_BODY ? "554 rejected" : "451 try again later");
			return true;
		}
		receivedMails.add(mail.toString());
		if (behavior == Behavior.NO_REPLY_TO_BODY) {
			closed.await();
		}
		if (behavior == Behavior.DISCONNECT_AFTER_BODY || behavior == Behavior.NO_REPLY_TO_BODY) {
			return false;
		}
		reply(output, "250 accepted");
		return true;
	}

	private static void reply(OutputStream output, String reply) throws IOException {
		output.write((reply + "\r\n").getBytes(StandardCharsets.UTF_8));
		output.flush();
	}
}
