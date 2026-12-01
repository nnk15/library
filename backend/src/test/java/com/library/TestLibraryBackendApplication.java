package com.library;

import org.springframework.boot.SpringApplication;

public class TestLibraryBackendApplication {

	public static void main(String[] args) {
		SpringApplication.from(LibraryBackendApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
