package com.store.shipping;

import com.store.audit.AuditLogService;
import com.store.cms.StoreSetting;
import com.store.cms.StoreSettingRepository;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;

@Service
public class ShippingConfigService {

    private final StoreSettingRepository settingRepository;
    private final AuditLogService auditLogService;

    public ShippingConfigService(StoreSettingRepository settingRepository,
                                 AuditLogService auditLogService) {
        this.settingRepository = settingRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public ShippingConfigDto getConfig() {
        BigDecimal flatRate = readDecimal("shipping.flat_rate", new BigDecimal("99.00"));
        BigDecimal freeThreshold = readDecimal("shipping.free_threshold", new BigDecimal("1499.00"));
        String estimatedDays = settingRepository.findBySettingKey("shipping.estimated_days")
                .map(StoreSetting::getSettingValue)
                .orElse("3-5 business days");
        return new ShippingConfigDto(flatRate, freeThreshold, estimatedDays);
    }

    @Transactional(readOnly = true)
    public BigDecimal calculateShipping(BigDecimal netMerchandiseSubtotal) {
        if (netMerchandiseSubtotal == null || netMerchandiseSubtotal.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        ShippingConfigDto config = getConfig();
        if (config.freeShippingThreshold().compareTo(BigDecimal.ZERO) > 0
                && netMerchandiseSubtotal.compareTo(config.freeShippingThreshold()) >= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return config.flatRate().setScale(2, RoundingMode.HALF_UP);
    }

    @Transactional
    public ShippingConfigDto updateConfig(ShippingConfigRequest request) {
        upsert("shipping.flat_rate", request.flatRate().setScale(2, RoundingMode.HALF_UP).toPlainString());
        upsert("shipping.free_threshold", request.freeShippingThreshold().setScale(2, RoundingMode.HALF_UP).toPlainString());
        upsert("shipping.estimated_days", request.estimatedDays().trim());

        auditLogService.record("SHIPPING_CONFIG_UPDATED", "StoreSetting", "shipping",
                Map.of("flatRate", request.flatRate(), "freeThreshold", request.freeShippingThreshold()));
        return getConfig();
    }

    private BigDecimal readDecimal(String key, BigDecimal fallback) {
        return settingRepository.findBySettingKey(key)
                .map(StoreSetting::getSettingValue)
                .map(v -> {
                    try {
                        return new BigDecimal(v.trim());
                    } catch (NumberFormatException e) {
                        return fallback;
                    }
                })
                .orElse(fallback);
    }

    private void upsert(String key, String value) {
        StoreSetting setting = settingRepository.findBySettingKey(key).orElseGet(() -> {
            StoreSetting s = new StoreSetting();
            s.setSettingKey(key);
            return s;
        });
        setting.setSettingValue(value);
        settingRepository.save(setting);
    }

    public record ShippingConfigDto(
            BigDecimal flatRate,
            BigDecimal freeShippingThreshold,
            String estimatedDays
    ) {}

    public record ShippingConfigRequest(
            @NotNull @DecimalMin("0.00") BigDecimal flatRate,
            @NotNull @DecimalMin("0.00") BigDecimal freeShippingThreshold,
            @NotBlank String estimatedDays
    ) {}
}
