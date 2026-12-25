package com.intellecta.intellecta_backend;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class IntellectaBackendApplication {

	public static void main(String[] args) {
		// now() must mean UTC on every machine, because the times are stored without a zone. This comes
		// first, because database drivers remember the time zone they were loaded in.
		TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
		SpringApplication.run(IntellectaBackendApplication.class, args);
	}

}
