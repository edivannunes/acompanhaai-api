package com.acompanhaai;

import com.acompanhaai.config.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(AppProperties.class)
public class AcompanhaAiApplication {

    public static void main(String[] args) {
        SpringApplication.run(AcompanhaAiApplication.class, args);
    }
}
