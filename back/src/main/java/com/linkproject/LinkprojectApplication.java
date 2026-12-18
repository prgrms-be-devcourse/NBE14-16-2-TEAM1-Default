package com.linkproject;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class LinkprojectApplication {

	public static void main(String[] args) {
		// 서버 위치와 관계없이 LocalDateTime.now() 등이 KST 기준으로 동작하게 한다
		TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));
		SpringApplication.run(LinkprojectApplication.class, args);
	}

}
