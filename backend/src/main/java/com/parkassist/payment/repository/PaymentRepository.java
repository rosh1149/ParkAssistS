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

    List<Payment> findAllBySessionIdOrderByPaymentTimeAsc(UUID sessionId);

    List<Payment> findAllBySessionIdIn(java.util.Collection<UUID> sessionIds);

    Optional<Payment> findByIdAndSessionFacilityId(UUID id, UUID facilityId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select payment from Payment payment where payment.id = :id and payment.session.facility.id = :facilityId")
    Optional<Payment> findByIdAndFacilityIdForUpdate(@org.springframework.data.repository.query.Param("id") UUID id,
                                                    @org.springframework.data.repository.query.Param("facilityId") UUID facilityId);

    @org.springframework.data.jpa.repository.Query("""
            select payment from Payment payment
            join fetch payment.session session join fetch session.vehicle join fetch session.ticket
            where session.facility.id = :facilityId and payment.paymentStatus = :status
            order by payment.paymentTime desc
            """)
    List<Payment> findAllByFacilityIdAndStatus(@org.springframework.data.repository.query.Param("facilityId") UUID facilityId,
                                               @org.springframework.data.repository.query.Param("status") PaymentStatus status);

    @org.springframework.data.jpa.repository.Query("""
            select payment from Payment payment
            join fetch payment.session session join fetch session.vehicle join fetch session.area
            where session.facility.id = :facilityId and payment.paymentTime >= :from and payment.paymentTime < :to
            """)
    List<Payment> findAllByFacilityIdAndPaymentTimeBetween(@org.springframework.data.repository.query.Param("facilityId") UUID facilityId,
                                                           @org.springframework.data.repository.query.Param("from") java.time.Instant from,
                                                           @org.springframework.data.repository.query.Param("to") java.time.Instant to);

    boolean existsBySessionFacilityIdAndTransactionReferenceIgnoreCaseAndPaymentStatusNot(UUID facilityId, String reference, PaymentStatus status);

    @org.springframework.data.jpa.repository.Query("""
            select payment from Payment payment
            join fetch payment.session session join fetch session.vehicle join fetch session.facility
            where session.facility.id in :facilityIds and payment.paymentTime >= :from and payment.paymentTime < :to
            """)
    List<Payment> findAllInFacilitiesBetween(@org.springframework.data.repository.query.Param("facilityIds") java.util.Collection<UUID> facilityIds,
                                             @org.springframework.data.repository.query.Param("from") java.time.Instant from,
                                             @org.springframework.data.repository.query.Param("to") java.time.Instant to);
}
