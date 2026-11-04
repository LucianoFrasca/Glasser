package com.glasser;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class GlasserApplication {

	public static void main(String[] args) {
		SpringApplication.run(GlasserApplication.class, args);
	}
}
