package com.parkassist.payment.controller;

import com.parkassist.auth.dto.AuthenticatedUser;
import com.parkassist.payment.dto.PaymentResponse;
import com.parkassist.payment.dto.RecordPaymentRequest;
import com.parkassist.payment.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@PreAuthorize("hasAnyRole('STAFF_ENTRY', 'STAFF_EXIT')")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/payments")
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentResponse record(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody RecordPaymentRequest request) {
        AuthenticatedUser user = AuthenticatedUser.from(jwt);
        return paymentService.record(user.facilityId(), user.userId(), request);
    }
}
