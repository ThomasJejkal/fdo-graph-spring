package edu.kit.datamanager.fdograph.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** The read-only REST service over the FDO graph. Ingest is a separate CLI. */
@SpringBootApplication
public class FdoGraphApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(FdoGraphApiApplication.class, args);
    }
}