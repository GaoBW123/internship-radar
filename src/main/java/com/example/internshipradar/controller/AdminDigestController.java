package com.example.internshipradar.controller;

import com.example.internshipradar.service.DigestDispatchService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/digests")
@RequiredArgsConstructor
public class AdminDigestController {

    private final DigestDispatchService digestDispatchService;

    @PostMapping("/run")
    public Map<String, Integer> run(@RequestParam(required = false) Integer ruleId) {
        return Map.of("deliveryCount", digestDispatchService.dispatchPending(ruleId));
    }
}
