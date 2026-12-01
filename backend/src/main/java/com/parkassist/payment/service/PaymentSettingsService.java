package com.parkassist.payment.service;

import com.parkassist.audit.entity.AuditActionType;
import com.parkassist.audit.service.AuditService;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.common.exception.BusinessRuleException;
import com.parkassist.common.exception.ResourceNotFoundException;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.repository.FacilityRepository;
import com.parkassist.payment.dto.AvailablePaymentMethodResponse;
import com.parkassist.payment.dto.PaymentSettingRequest;
import com.parkassist.payment.dto.PaymentSettingResponse;
import com.parkassist.payment.entity.PaymentMethod;
import com.parkassist.payment.entity.PaymentMethodSetting;
import com.parkassist.payment.repository.PaymentMethodSettingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Facility payment-method configuration. Facilities without saved settings keep the original behaviour:
 * cash, UPI, card and "other" are accepted and bank transfer is off until an administrator configures it.
 */
@Service
public class PaymentSettingsService {
    private static final Pattern IFSC = Pattern.compile("^[A-Z]{4}0[A-Z0-9]{6}$");
    private static final Pattern ACCOUNT_NUMBER = Pattern.compile("^[0-9]{9,18}$");
    private static final Pattern UPI_ID = Pattern.compile("^[a-zA-Z0-9._-]{2,256}@[a-zA-Z][a-zA-Z0-9]{1,63}$");
    private static final Pattern PERSON_NAME = Pattern.compile("^[\\p{L} .'&()-]{2,120}$");

    private final PaymentMethodSettingRepository repository;
    private final FacilityRepository facilityRepository;
    private final UserRepository userRepository;
    private final SensitiveDataCipher cipher;
    private final AuditService auditService;

    public PaymentSettingsService(PaymentMethodSettingRepository repository, FacilityRepository facilityRepository,
                                  UserRepository userRepository, SensitiveDataCipher cipher, AuditService auditService) {
        this.repository = repository;
        this.facilityRepository = facilityRepository;
        this.userRepository = userRepository;
        this.cipher = cipher;
        this.auditService = auditService;
    }

    public static boolean enabledByDefault(PaymentMethod method) {
        return method != PaymentMethod.BANK_TRANSFER;
    }

    public static String defaultLabel(PaymentMethod method) {
        return switch (method) {
            case CASH -> "Cash";
            case UPI -> "UPI";
            case CARD -> "Card";
            case OTHER -> "Other";
            case BANK_TRANSFER -> "Bank transfer";
        };
    }

    @Transactional(readOnly = true)
    public List<PaymentSettingResponse> list(UUID facilityId) {
        Map<PaymentMethod, PaymentMethodSetting> saved = saved(facilityId);
        List<PaymentSettingResponse> responses = new ArrayList<>();
        for (PaymentMethod method : PaymentMethod.values()) {
            responses.add(adminResponse(method, saved.get(method)));
        }
        return responses;
    }

    @Transactional(readOnly = true)
    public List<AvailablePaymentMethodResponse> available(UUID facilityId) {
        Map<PaymentMethod, PaymentMethodSetting> saved = saved(facilityId);
        List<AvailablePaymentMethodResponse> responses = new ArrayList<>();
        for (PaymentMethod method : PaymentMethod.values()) {
            PaymentMethodSetting setting = saved.get(method);
            if (!isEnabled(method, setting)) continue;
            AvailablePaymentMethodResponse.PayeeDetails payee = null;
            if (setting != null && (method == PaymentMethod.BANK_TRANSFER || method == PaymentMethod.UPI)) {
                payee = new AvailablePaymentMethodResponse.PayeeDetails(
                        setting.getAccountHolderName(), setting.getBankName(),
                        method == PaymentMethod.BANK_TRANSFER ? cipher.decrypt(setting.getAccountNumberEncrypted()) : null,
                        setting.getIfscCode(), setting.getBranchName(), setting.getUpiId());
            }
            responses.add(new AvailablePaymentMethodResponse(method, label(method, setting),
                    setting == null ? null : setting.getInstructions(), method.requiresVerification(), payee));
        }
        return responses;
    }

    @Transactional(readOnly = true)
    public void assertEnabled(UUID facilityId, PaymentMethod method) {
        PaymentMethodSetting setting = repository.findByFacilityIdAndMethod(facilityId, method).orElse(null);
        if (!isEnabled(method, setting)) {
            throw new BusinessRuleException("PAYMENT_METHOD_DISABLED",
                    label(method, setting) + " payments are not enabled for this facility.");
        }
    }

    @Transactional
    public PaymentSettingResponse update(UUID facilityId, UUID userId, PaymentMethod method, PaymentSettingRequest request) {
        Facility facility = facilityRepository.findById(facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));
        User actor = userRepository.findByIdAndFacilityId(userId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        PaymentMethodSetting setting = repository.findByFacilityIdAndMethod(facilityId, method)
                .orElseGet(() -> new PaymentMethodSetting(facility, method));

        String holder = clean(request.accountHolderName());
        String bank = clean(request.bankName());
        String ifsc = clean(request.ifscCode()) == null ? null : clean(request.ifscCode()).toUpperCase(Locale.ROOT);
        String branch = clean(request.branchName());
        String upi = clean(request.upiId());
        String accountNumber = clean(request.accountNumber()) == null ? null : request.accountNumber().replaceAll("\\s", "");

        if (holder != null && !PERSON_NAME.matcher(holder).matches()) throw invalid("Account holder name contains invalid characters.");
        if (ifsc != null && !IFSC.matcher(ifsc).matches()) throw invalid("IFSC must be 11 characters: 4 letters, 0, then 6 letters or digits (e.g. HDFC0001234).");
        if (accountNumber != null && !ACCOUNT_NUMBER.matcher(accountNumber).matches()) throw invalid("Bank account number must be 9 to 18 digits.");
        if (upi != null && !UPI_ID.matcher(upi).matches()) throw invalid("Enter a valid UPI ID (e.g. parking@okhdfcbank).");

        boolean hasStoredAccount = setting.getAccountNumberEncrypted() != null && cipher.decrypt(setting.getAccountNumberEncrypted()) != null;
        if (method == PaymentMethod.BANK_TRANSFER && request.enabled()) {
            if (holder == null || bank == null || ifsc == null || (accountNumber == null && !hasStoredAccount)) {
                throw invalid("Bank transfer needs the account holder name, bank name, account number and IFSC code before it can be enabled.");
            }
        }
        if (!request.enabled() && enabledCountExcluding(facilityId, method) == 0) {
            throw invalid("At least one payment method must remain enabled.");
        }

        setting.setEnabled(request.enabled());
        setting.setDisplayLabel(clean(request.displayLabel()));
        setting.setInstructions(clean(request.instructions()));
        setting.setUpdatedBy(actor);
        if (method == PaymentMethod.BANK_TRANSFER) {
            setting.setAccountHolderName(holder);
            setting.setBankName(bank);
            setting.setIfscCode(ifsc);
            setting.setBranchName(branch);
            setting.setUpiId(upi);
            if (accountNumber != null) {
                setting.setAccountNumber(cipher.encrypt(accountNumber), accountNumber.substring(accountNumber.length() - 4));
            }
        } else if (method == PaymentMethod.UPI) {
            setting.setUpiId(upi);
            setting.setAccountHolderName(holder);
        }
        PaymentMethodSetting saved = repository.saveAndFlush(setting);
        auditService.record(facility, actor, AuditActionType.PAYMENT_CONFIG_UPDATED, null, null,
                label(method, saved) + " settings updated: " + (saved.isEnabled() ? "enabled" : "disabled")
                        + (saved.getAccountNumberLast4() != null && method == PaymentMethod.BANK_TRANSFER
                        ? ", account ending " + saved.getAccountNumberLast4() : ""));
        return adminResponse(method, saved);
    }

    private long enabledCountExcluding(UUID facilityId, PaymentMethod excluded) {
        Map<PaymentMethod, PaymentMethodSetting> saved = saved(facilityId);
        long count = 0;
        for (PaymentMethod method : PaymentMethod.values()) {
            if (method != excluded && isEnabled(method, saved.get(method))) count++;
        }
        return count;
    }

    private Map<PaymentMethod, PaymentMethodSetting> saved(UUID facilityId) {
        Map<PaymentMethod, PaymentMethodSetting> map = new EnumMap<>(PaymentMethod.class);
        repository.findAllByFacilityId(facilityId).forEach(setting -> map.put(setting.getMethod(), setting));
        return map;
    }

    private static boolean isEnabled(PaymentMethod method, PaymentMethodSetting setting) {
        return setting == null ? enabledByDefault(method) : setting.isEnabled();
    }

    private static String label(PaymentMethod method, PaymentMethodSetting setting) {
        return setting != null && setting.getDisplayLabel() != null ? setting.getDisplayLabel() : defaultLabel(method);
    }

    private PaymentSettingResponse adminResponse(PaymentMethod method, PaymentMethodSetting setting) {
        if (setting == null) {
            return new PaymentSettingResponse(method, enabledByDefault(method), false, defaultLabel(method), null,
                    null, null, null, false, null, null, null, null, null, null);
        }
        String accountNumber = cipher.decrypt(setting.getAccountNumberEncrypted());
        return new PaymentSettingResponse(method, setting.isEnabled(), true, label(method, setting), setting.getInstructions(),
                setting.getAccountHolderName(), accountNumber,
                setting.getAccountNumberLast4() == null ? null : "•••• " + setting.getAccountNumberLast4(),
                setting.getAccountNumberEncrypted() != null && accountNumber == null,
                setting.getBankName(), setting.getIfscCode(), setting.getBranchName(), setting.getUpiId(),
                setting.getUpdatedAt(), setting.getUpdatedBy() == null ? null : setting.getUpdatedBy().getName());
    }

    private static String clean(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static BusinessRuleException invalid(String message) {
        return new BusinessRuleException("INVALID_PAYMENT_SETTINGS", message);
    }
}
