package com.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

// @SpringBootApplication does 3 things at once:
//   1. Marks this class as configuration
//   2. Enables auto-configuration (Redis, Security, Gateway setup from pom.xml)
//   3. Scans the entire com.gateway package for @Component, @Service, @RestController
@SpringBootApplication
public class ApiGatewayApplication {

    public static void main(String[] args) {
        // Boots the entire Spring application:
        //   - reads application.yml
        //   - connects to Redis
        //   - registers all filters
        //   - sets up routes
        //   - starts server on port 8080
        SpringApplication.run(ApiGatewayApplication.class, args);
    }
}
