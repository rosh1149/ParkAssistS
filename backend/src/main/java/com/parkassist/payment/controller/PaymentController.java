package com.parkassist.payment.controller;

import com.parkassist.auth.dto.AuthenticatedUser;
import com.parkassist.payment.dto.PaymentResponse;
import com.parkassist.payment.dto.RecordPaymentRequest;
import com.parkassist.payment.dto.VerifyPaymentRequest;
import com.parkassist.payment.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class PaymentController {
    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/payments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('STAFF_ENTRY', 'STAFF_EXIT')")
    public PaymentResponse record(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody RecordPaymentRequest request) {
        AuthenticatedUser user = AuthenticatedUser.from(jwt);
        return paymentService.record(user.facilityId(), user.userId(), request);
    }

    /** Payments awaiting verification (bank transfers). */
    @GetMapping("/payments/pending")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF_EXIT')")
    public List<PaymentResponse> pending(@AuthenticationPrincipal Jwt jwt) {
        return paymentService.pending(AuthenticatedUser.from(jwt).facilityId());
    }

    @PostMapping("/payments/{paymentId}/verify")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF_EXIT')")
    public PaymentResponse verify(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID paymentId,
                                  @Valid @RequestBody VerifyPaymentRequest request) {
        AuthenticatedUser user = AuthenticatedUser.from(jwt);
        return paymentService.verify(user.facilityId(), user.userId(), paymentId, request.approved(), request.note());
    }
}
