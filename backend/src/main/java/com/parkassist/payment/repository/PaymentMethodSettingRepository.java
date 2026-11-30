package com.parkassist.payment.repository;

import com.parkassist.payment.entity.PaymentMethod;
import com.parkassist.payment.entity.PaymentMethodSetting;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentMethodSettingRepository extends JpaRepository<PaymentMethodSetting, UUID> {
    List<PaymentMethodSetting> findAllByFacilityId(UUID facilityId);

    Optional<PaymentMethodSetting> findByFacilityIdAndMethod(UUID facilityId, PaymentMethod method);
}
