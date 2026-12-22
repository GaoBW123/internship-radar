package com.example.internshipradar.controller;

import com.example.internshipradar.model.SubscriptionRequest;
import com.example.internshipradar.model.SubscriptionView;
import com.example.internshipradar.service.SubscriptionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/subscriptions")
@RequiredArgsConstructor
public class SubscriptionController {

    private final SubscriptionService subscriptionService;

    @PostMapping
    public SubscriptionView subscribe(@RequestBody SubscriptionRequest request) {
        return subscriptionService.requestSubscription(request);
    }

    @GetMapping("/confirm")
    public SubscriptionView confirm(@RequestParam("token") String token) {
        return subscriptionService.confirmSubscription(token);
    }

    @GetMapping("/manage")
    public SubscriptionView manage(@RequestParam("token") String token) {
        return subscriptionService.getSubscription(token);
    }

    @PutMapping("/manage")
    public SubscriptionView update(@RequestParam("token") String token,
                                   @RequestBody SubscriptionRequest request) {
        return subscriptionService.updateSubscription(token, request);
    }

    @DeleteMapping("/manage")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unsubscribe(@RequestParam("token") String token) {
        subscriptionService.unsubscribe(token);
    }
}
