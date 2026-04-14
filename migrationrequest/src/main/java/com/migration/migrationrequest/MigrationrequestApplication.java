package com.migration.migrationrequest;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class MigrationrequestApplication {

	public static void main(String[] args) {
		SpringApplication.run(MigrationrequestApplication.class, args);
	}

}
