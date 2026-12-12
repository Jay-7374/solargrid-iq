package com.solargrid.solargrid_iq;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class SolargridIqApplication {

	public static void main(String[] args) {
		SpringApplication.run(SolargridIqApplication.class, args);
	}

}
