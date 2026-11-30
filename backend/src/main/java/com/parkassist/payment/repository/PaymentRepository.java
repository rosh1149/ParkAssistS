package com.parkassist.payment.repository;

import com.parkassist.payment.entity.Payment;
import com.parkassist.payment.entity.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    List<Payment> findAllBySessionFacilityId(UUID facilityId);

    List<Payment> findAllBySessionIdAndSessionFacilityId(UUID sessionId, UUID facilityId);

    Optional<Payment> findFirstBySessionIdAndPaymentStatusOrderByPaymentTimeDesc(UUID sessionId, PaymentStatus paymentStatus);

    Optional<Payment> findByIdAndSessionIdAndSessionFacilityId(UUID id, UUID sessionId, UUID facilityId);
}
