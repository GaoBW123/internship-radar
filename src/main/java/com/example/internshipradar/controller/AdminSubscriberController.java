package com.example.internshipradar.controller;

import com.example.internshipradar.model.AdminSubscriberView;
import com.example.internshipradar.service.SubscriptionService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/subscribers")
@RequiredArgsConstructor
public class AdminSubscriberController {

    private final SubscriptionService subscriptionService;

    @GetMapping
    public List<AdminSubscriberView> list() {
        return subscriptionService.listSubscribers();
    }
}
