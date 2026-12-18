package com.store.cms;

import com.store.audit.AuditLogService;
import com.store.category.CategoryService;
import com.store.config.AppProperties;
import com.store.exception.ResourceNotFoundException;
import com.store.product.ProductDtos;
import com.store.product.ProductService;
import com.store.storage.GcsStorageService;
import com.store.storage.MediaCategory;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.*;

@Service
public class CmsAndSettingsService {

    private final BannerRepository bannerRepository;
    private final HomepageSectionRepository sectionRepository;
    private final StoreSettingRepository settingRepository;
    private final NewsletterSubscriberRepository newsletterRepository;
    private final CategoryService categoryService;
    private final ProductService productService;
    private final GcsStorageService gcsStorageService;
    private final AuditLogService auditLogService;
    private final AppProperties appProperties;

    public CmsAndSettingsService(BannerRepository bannerRepository,
                                 HomepageSectionRepository sectionRepository,
                                 StoreSettingRepository settingRepository,
                                 NewsletterSubscriberRepository newsletterRepository,
                                 CategoryService categoryService,
                                 ProductService productService,
                                 GcsStorageService gcsStorageService,
                                 AuditLogService auditLogService,
                                 AppProperties appProperties) {
        this.bannerRepository = bannerRepository;
        this.sectionRepository = sectionRepository;
        this.settingRepository = settingRepository;
        this.newsletterRepository = newsletterRepository;
        this.categoryService = categoryService;
        this.productService = productService;
        this.gcsStorageService = gcsStorageService;
        this.auditLogService = auditLogService;
        this.appProperties = appProperties;
    }

    @Transactional(readOnly = true)
    public HomepagePayloadDto getPublicHomepage() {
        Instant now = Instant.now();
        List<BannerDto> activeBanners = bannerRepository.findByActiveTrueOrderByDisplayOrderAscIdAsc()
                .stream()
                .filter(b -> (b.getStartsAt() == null || !now.isBefore(b.getStartsAt()))
                        && (b.getEndsAt() == null || !now.isAfter(b.getEndsAt())))
                .map(this::toBannerDto)
                .toList();

        var categories = categoryService.listPublicTree().stream()
                .filter(CategoryService.CategoryDto::isFeatured)
                .toList();
        if (categories.isEmpty()) {
            categories = categoryService.listPublicTree().stream().limit(6).toList();
        }

        List<HomepageSectionDto> sections = sectionRepository.findAllByOrderByDisplayOrderAsc()
                .stream()
                .filter(HomepageSection::isActive)
                .map(s -> {
                    int limit = Math.min(Math.max(s.getMaxItems(), 1), 16);
                    List<ProductDtos.ProductSummaryDto> products = switch (s.getSectionKey()) {
                        case "TRENDING" -> productService.searchPublic(
                                null, null, null, null, null, null, null, null, null, null, true, null, null, "popularity", 0, limit).items();
                        case "BESTSELLER" -> productService.searchPublic(
                                null, null, null, null, null, null, null, null, null, true, null, null, null, "popularity", 0, limit).items();
                        case "NEW_ARRIVAL" -> productService.searchPublic(
                                null, null, null, null, null, null, null, null, null, null, null, true, null, "newest", 0, limit).items();
                        case "DISCOUNTED" -> productService.searchPublic(
                                null, null, null, null, null, null, null, null, null, null, null, null, true, "popularity", 0, limit).items();
                        default -> productService.searchPublic(
                                null, null, null, null, null, null, null, null, true, null, null, null, null, "rating", 0, limit).items();
                    };
                    return new HomepageSectionDto(s.getSectionKey(), s.getTitle(), s.getSubtitle(), s.getDisplayOrder(), products);
                })
                .toList();

        return new HomepagePayloadDto(
                activeBanners,
                categories,
                sections,
                getPublicSettings()
        );
    }

    @Transactional(readOnly = true)
    public Map<String, String> getPublicSettings() {
        Map<String, String> map = new LinkedHashMap<>();
        for (StoreSetting s : settingRepository.findAll()) {
            String k = s.getSettingKey();
            if (k.startsWith("store.") || k.startsWith("shipping.") || k.startsWith("tax.")
                    || k.startsWith("social.") || k.startsWith("policy.")) {
                map.put(k, s.getSettingValue());
            }
        }
        map.put("payment.mode", "PREPAID_ONLY");
        return map;
    }

    @Transactional(readOnly = true)
    public AdminSettingsDto getAdminSettings() {
        Map<String, String> settings = new LinkedHashMap<>();
        settingRepository.findAll().forEach(s -> settings.put(s.getSettingKey(), s.getSettingValue()));
        // Never expose secret keys in admin UI
        return new AdminSettingsDto(
                settings,
                appProperties.getRazorpay().isConfigured(),
                appProperties.getGcs().isConfigured(),
                appProperties.getMail().isEnabled(),
                "PREPAID_ONLY"
        );
    }

    @Transactional
    public AdminSettingsDto updateSettings(Map<String, String> updates) {
        for (Map.Entry<String, String> entry : updates.entrySet()) {
            String key = entry.getKey();
            if (key == null || key.isBlank()) continue;
            // Block any attempt to store COD or payment secret keys in settings table
            String lower = key.toLowerCase(Locale.ROOT);
            if (lower.contains("cod") || lower.contains("secret") || lower.contains("password")) {
                continue;
            }
            StoreSetting setting = settingRepository.findBySettingKey(key).orElseGet(() -> {
                StoreSetting s = new StoreSetting();
                s.setSettingKey(key);
                return s;
            });
            setting.setSettingValue(entry.getValue());
            settingRepository.save(setting);
        }
        auditLogService.record("STORE_SETTINGS_UPDATED", "StoreSetting", "bulk", Map.of("keys", updates.keySet()));
        return getAdminSettings();
    }

    @Transactional
    public String uploadStoreLogo(MultipartFile file) {
        String oldKey = settingRepository.findBySettingKey("store.logo_object_key")
                .map(StoreSetting::getSettingValue).orElse(null);
        var uploaded = gcsStorageService.uploadPublicMedia(file, MediaCategory.STORE, false);

        upsertSetting("store.logo_object_key", uploaded.objectKey());
        upsertSetting("store.logo_url", uploaded.publicUrl());

        if (oldKey != null && !oldKey.isBlank()) {
            gcsStorageService.deleteSafely(oldKey, null);
        }
        return uploaded.publicUrl();
    }

    @Transactional(readOnly = true)
    public List<BannerDto> listAllBanners() {
        return bannerRepository.findAllByOrderByDisplayOrderAscIdAsc()
                .stream().map(this::toBannerDto).toList();
    }

    @Transactional
    public BannerDto createBanner(BannerRequest req, MultipartFile desktopImage, MultipartFile mobileImage) {
        var uploadedDesktop = gcsStorageService.uploadPublicMedia(desktopImage, MediaCategory.BANNERS, true);
        String mobileKey = null;
        String mobileUrl = null;
        if (mobileImage != null && !mobileImage.isEmpty()) {
            var uploadedMobile = gcsStorageService.uploadPublicMedia(mobileImage, MediaCategory.BANNERS, false);
            mobileKey = uploadedMobile.objectKey();
            mobileUrl = uploadedMobile.publicUrl();
        }

        Banner b = new Banner();
        applyBannerFields(b, req);
        b.setImageObjectKey(uploadedDesktop.objectKey());
        b.setImageUrl(uploadedDesktop.publicUrl());
        b.setMobileImageObjectKey(mobileKey);
        b.setMobileImageUrl(mobileUrl);

        b = bannerRepository.save(b);
        auditLogService.record("BANNER_CREATED", "Banner", b.getId().toString(), Map.of("title", b.getTitle()));
        return toBannerDto(b);
    }

    @Transactional
    public BannerDto updateBanner(Long id, BannerRequest req, MultipartFile desktopImage, MultipartFile mobileImage) {
        Banner b = bannerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Banner not found"));
        applyBannerFields(b, req);

        if (desktopImage != null && !desktopImage.isEmpty()) {
            String oldKey = b.getImageObjectKey();
            var uploaded = gcsStorageService.uploadPublicMedia(desktopImage, MediaCategory.BANNERS, true);
            b.setImageObjectKey(uploaded.objectKey());
            b.setImageUrl(uploaded.publicUrl());
            if (oldKey != null && bannerRepository.countByImageObjectKey(oldKey) == 0) {
                gcsStorageService.deleteSafely(oldKey, null);
            }
        }
        if (mobileImage != null && !mobileImage.isEmpty()) {
            String oldMob = b.getMobileImageObjectKey();
            var uploadedMob = gcsStorageService.uploadPublicMedia(mobileImage, MediaCategory.BANNERS, false);
            b.setMobileImageObjectKey(uploadedMob.objectKey());
            b.setMobileImageUrl(uploadedMob.publicUrl());
            if (oldMob != null) {
                gcsStorageService.deleteSafely(oldMob, null);
            }
        }
        b = bannerRepository.save(b);
        return toBannerDto(b);
    }

    @Transactional
    public void deleteBanner(Long id) {
        Banner b = bannerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Banner not found"));
        String key = b.getImageObjectKey();
        String mobKey = b.getMobileImageObjectKey();
        bannerRepository.delete(b);
        bannerRepository.flush();
        if (key != null && bannerRepository.countByImageObjectKey(key) == 0) {
            gcsStorageService.deleteSafely(key, null);
        }
        if (mobKey != null) {
            gcsStorageService.deleteSafely(mobKey, null);
        }
    }

    @Transactional(readOnly = true)
    public List<HomepageSection> listAllSections() {
        return sectionRepository.findAllByOrderByDisplayOrderAsc();
    }

    @Transactional
    public HomepageSection updateSection(String sectionKey, SectionUpdateRequest req) {
        HomepageSection section = sectionRepository.findBySectionKey(sectionKey)
                .orElseThrow(() -> new ResourceNotFoundException("Section not found: " + sectionKey));
        section.setTitle(req.title().trim());
        section.setSubtitle(req.subtitle());
        section.setDisplayOrder(req.displayOrder());
        section.setMaxItems(req.maxItems());
        section.setActive(req.active());
        return sectionRepository.save(section);
    }

    @Transactional
    public void subscribeNewsletter(String email) {
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        NewsletterSubscriber sub = newsletterRepository.findByEmailIgnoreCase(normalized).orElseGet(() -> {
            NewsletterSubscriber s = new NewsletterSubscriber();
            s.setEmail(normalized);
            return s;
        });
        sub.setActive(true);
        newsletterRepository.save(sub);
    }

    private void applyBannerFields(Banner b, BannerRequest req) {
        b.setTitle(req.title().trim());
        b.setSubtitle(req.subtitle());
        b.setBadgeText(req.badgeText());
        b.setCtaLabel(req.ctaLabel());
        b.setCtaUrl(req.ctaUrl());
        b.setPlacement(req.placement() != null && !req.placement().isBlank() ? req.placement().toUpperCase(Locale.ROOT) : "HERO");
        b.setDisplayOrder(req.displayOrder() != null ? req.displayOrder() : 0);
        b.setActive(req.active() == null || req.active());
        b.setStartsAt(req.startsAt());
        b.setEndsAt(req.endsAt());
    }

    private void upsertSetting(String key, String value) {
        StoreSetting s = settingRepository.findBySettingKey(key).orElseGet(() -> {
            StoreSetting ns = new StoreSetting();
            ns.setSettingKey(key);
            return ns;
        });
        s.setSettingValue(value);
        settingRepository.save(s);
    }

    private BannerDto toBannerDto(Banner b) {
        return new BannerDto(
                b.getId(), b.getTitle(), b.getSubtitle(), b.getBadgeText(),
                b.getCtaLabel(), b.getCtaUrl(), b.getPlacement(),
                b.getImageUrl(), b.getMobileImageUrl(), b.getDisplayOrder(), b.isActive()
        );
    }

    public record BannerRequest(
            @NotBlank String title,
            String subtitle,
            String badgeText,
            String ctaLabel,
            String ctaUrl,
            String placement,
            Integer displayOrder,
            Boolean active,
            Instant startsAt,
            Instant endsAt
    ) {}

    public record BannerDto(
            Long id, String title, String subtitle, String badgeText,
            String ctaLabel, String ctaUrl, String placement,
            String imageUrl, String mobileImageUrl, int displayOrder, boolean active
    ) {}

    public record HomepageSectionDto(
            String sectionKey, String title, String subtitle, int displayOrder,
            List<ProductDtos.ProductSummaryDto> products
    ) {}

    public record HomepagePayloadDto(
            List<BannerDto> banners,
            List<CategoryService.CategoryDto> featuredCategories,
            List<HomepageSectionDto> sections,
            Map<String, String> settings
    ) {}

    public record SectionUpdateRequest(
            @NotBlank String title,
            String subtitle,
            int displayOrder,
            int maxItems,
            boolean active
    ) {}

    public record AdminSettingsDto(
            Map<String, String> settings,
            boolean razorpayConfigured,
            boolean gcsConfigured,
            boolean smtpEnabled,
            String paymentMode
    ) {}

    public record NewsletterRequest(@NotBlank @Email String email) {}
}
