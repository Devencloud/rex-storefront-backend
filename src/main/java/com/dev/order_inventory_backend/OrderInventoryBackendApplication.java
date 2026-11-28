package com.dev.order_inventory_backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class OrderInventoryBackendApplication {

	public static void main(String[] args) {
		SpringApplication.run(OrderInventoryBackendApplication.class, args);
	}

}
