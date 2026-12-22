package com.example.internshipradar.controller;

import com.example.internshipradar.model.RuleRequest;
import com.example.internshipradar.model.RuleView;
import com.example.internshipradar.service.SubscriptionRuleService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/rules")
@RequiredArgsConstructor
public class AdminRuleController {

    private final SubscriptionRuleService subscriptionRuleService;

    @GetMapping
    public List<RuleView> list() {
        return subscriptionRuleService.list();
    }

    @GetMapping("/{id}")
    public RuleView get(@PathVariable("id") Integer id) {
        return subscriptionRuleService.get(id);
    }

    @PostMapping
    public RuleView create(@RequestBody RuleRequest request) {
        return subscriptionRuleService.create(request);
    }

    @PutMapping("/{id}")
    public RuleView update(@PathVariable("id") Integer id, @RequestBody RuleRequest request) {
        return subscriptionRuleService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable("id") Integer id) {
        subscriptionRuleService.delete(id);
    }
}
