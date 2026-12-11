package com.stylesquare;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@org.springframework.scheduling.annotation.EnableScheduling
public class StyleSquareApplication {
    public static void main(String[] args) {
        SpringApplication.run(StyleSquareApplication.class, args);
    }
}


