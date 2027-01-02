package com.linkproject.auth.social;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.test.context.DynamicPropertyRegistry;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** 카카오·구글 대신 응답하는 서버. 인가 코드를 그대로 토큰으로 주고, 그 토큰에 정해 둔 사용자 정보를 돌려준다. */
public class FakeSocialServer {

	private final HttpServer server;
	private final Map<String, String> usersByCode = new ConcurrentHashMap<>();
	private volatile String lastTokenRequest;

	public FakeSocialServer() {
		try {
			server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
		} catch (IOException exception) {
			throw new IllegalStateException(exception);
		}
		server.createContext("/token", this::token);
		server.createContext("/user", this::user);
		server.start();
	}

	public void register(DynamicPropertyRegistry registry) {
		String origin = "http://localhost:" + server.getAddress().getPort();
		for (String provider : new String[] {"kakao", "google"}) {
			String prefix = "social-login.providers." + provider;
			registry.add(prefix + ".client-id", () -> provider + "-id");
			registry.add(prefix + ".client-secret", () -> provider + "-secret");
			registry.add(prefix + ".token-uri", () -> origin + "/token");
			registry.add(prefix + ".user-info-uri", () -> origin + "/user");
		}
	}

	public void addUser(String code, String json) {
		usersByCode.put(code, json);
	}

	public String getLastTokenRequest() {
		return lastTokenRequest;
	}

	public void stop() {
		server.stop(0);
	}

	private void token(HttpExchange exchange) throws IOException {
		String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
		lastTokenRequest = request;
		String code = request.replaceAll(".*code=([^&]+)$", "$1");
		if (usersByCode.containsKey(code)) {
			respond(exchange, 200, "{\"access_token\":\"" + code + "\"}");
		} else {
			respond(exchange, 400, "{\"error\":\"invalid_grant\",\"error_description\":\"code=" + code + "\"}");
		}
	}

	private void user(HttpExchange exchange) throws IOException {
		String authorization = exchange.getRequestHeaders().getFirst("Authorization");
		respond(exchange, 200, usersByCode.get(authorization.substring("Bearer ".length())));
	}

	private static void respond(HttpExchange exchange, int status, String json) throws IOException {
		byte[] body = json.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type", "application/json;charset=UTF-8");
		exchange.sendResponseHeaders(status, body.length);
		exchange.getResponseBody().write(body);
		exchange.close();
	}
}
