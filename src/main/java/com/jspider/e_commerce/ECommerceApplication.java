package com.jspider.e_commerce;

import java.util.Map;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling // RefreshTokenService deletes expired login sessions every hour
public class ECommerceApplication {

	public static void main(String[] args) {
		SpringApplication app = new SpringApplication(ECommerceApplication.class);
		// Spring's default upload limit is 1 MB, too small for phone photos. Profile photos may be
		// up to 5 MB. Defaults only: application.properties can still override them.
		app.setDefaultProperties(Map.of(
				"spring.servlet.multipart.max-file-size", "5MB",
				"spring.servlet.multipart.max-request-size", "6MB"));
		app.run(args);
	}

}
