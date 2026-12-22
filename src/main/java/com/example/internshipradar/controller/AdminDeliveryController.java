package com.example.internshipradar.controller;

import com.example.internshipradar.model.AdminDeliveryView;
import com.example.internshipradar.service.DeliveryAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/deliveries")
@RequiredArgsConstructor
public class AdminDeliveryController {

    private final DeliveryAdminService deliveryAdminService;

    @GetMapping
    public List<AdminDeliveryView> list() {
        return deliveryAdminService.list();
    }

    @PostMapping("/{id}/retry")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retry(@PathVariable("id") Long id) {
        deliveryAdminService.retry(id);
    }
}
