package com.example.podpoc;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI podCommunicationOpenAPI() {
        return new OpenAPI().info(new Info()
                .title("OpenShift Pod Communication POC API")
                .version("1.0.0")
                .description("""
                        Demonstrates pod identity, direct pod-IP HTTP communication,
                        and Kubernetes Service-based load-balanced communication.
                        Direct pod-IP calls are for controlled testing only.
                        """));
    }
}
