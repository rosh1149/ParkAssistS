package com.parkassist.auth.controller;

import com.parkassist.auth.dto.AdminRecoveryRequest;
import com.parkassist.auth.dto.AdminRecoveryResponse;
import com.parkassist.auth.service.AdminRecoveryService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
public class AdminRecoveryController {

    private final AdminRecoveryService adminRecoveryService;

    public AdminRecoveryController(AdminRecoveryService adminRecoveryService) {
        this.adminRecoveryService = adminRecoveryService;
    }

    @PostMapping("/admin-recovery")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminRecoveryResponse recover(
            @RequestHeader(name = "X-Admin-Recovery-Token", required = false) String recoveryToken,
            @Valid @RequestBody AdminRecoveryRequest request
    ) {
        return adminRecoveryService.recover(recoveryToken, request);
    }
}
