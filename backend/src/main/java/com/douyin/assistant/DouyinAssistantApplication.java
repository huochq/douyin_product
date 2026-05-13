package com.douyin.assistant;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.douyin.assistant.module.*.mapper")
public class DouyinAssistantApplication {

    public static void main(String[] args) {
        SpringApplication.run(DouyinAssistantApplication.class, args);
    }
}
