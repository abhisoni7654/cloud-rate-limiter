package com.example.cloud_rate_limiter.controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ApiController {
    @GetMapping("/health")
    public String health() {
        return "Application is running!";
    }

    @GetMapping("/data")
    public String getData() {
        return "Here is your requested data!";
    }
}
