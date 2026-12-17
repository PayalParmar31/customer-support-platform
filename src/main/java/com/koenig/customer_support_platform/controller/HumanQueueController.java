package com.koenig.customer_support_platform.controller;

import com.koenig.customer_support_platform.dto.ApiResponse;
import com.koenig.customer_support_platform.dto.HumanQueueRequest;
import com.koenig.customer_support_platform.dto.HumanQueueResponse;
import com.koenig.customer_support_platform.service.HumanQueueService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/human-queue")
public class HumanQueueController {
    private final HumanQueueService queueService;

    public HumanQueueController(HumanQueueService queueService) {
        this.queueService = queueService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<HumanQueueResponse>> enqueue(@Valid @RequestBody HumanQueueRequest request) {
        HumanQueueResponse response = queueService.enqueue(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<HumanQueueResponse>>> list() {
        List<HumanQueueResponse> responses = queueService.list();
        return ResponseEntity.ok(ApiResponse.success(responses));
    }
}