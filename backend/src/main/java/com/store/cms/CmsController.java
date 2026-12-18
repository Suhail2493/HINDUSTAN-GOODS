package com.store.cms;

import com.store.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
public class CmsController {

    private final CmsAndSettingsService cmsService;

    public CmsController(CmsAndSettingsService cmsService) {
        this.cmsService = cmsService;
    }

    @GetMapping("/api/v1/cms/homepage")
    public ResponseEntity<ApiResponse<CmsAndSettingsService.HomepagePayloadDto>> getHomepage() {
        return ResponseEntity.ok(ApiResponse.ok(cmsService.getPublicHomepage()));
    }

    @GetMapping("/api/v1/cms/settings")
    public ResponseEntity<ApiResponse<Map<String, String>>> getPublicSettings() {
        return ResponseEntity.ok(ApiResponse.ok(cmsService.getPublicSettings()));
    }

    @PostMapping("/api/v1/newsletter/subscribe")
    public ResponseEntity<ApiResponse<Void>> subscribe(
            @Valid @RequestBody CmsAndSettingsService.NewsletterRequest request) {
        cmsService.subscribeNewsletter(request.email());
        return ResponseEntity.ok(ApiResponse.okMessage("Subscribed to newsletter"));
    }

    // --- Admin CMS & Settings ---

    @GetMapping("/api/v1/admin/cms/banners")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<ApiResponse<List<CmsAndSettingsService.BannerDto>>> listBanners() {
        return ResponseEntity.ok(ApiResponse.ok(cmsService.listAllBanners()));
    }

    @PostMapping(value = "/api/v1/admin/cms/banners", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<ApiResponse<CmsAndSettingsService.BannerDto>> createBanner(
            @RequestPart("banner") @Valid CmsAndSettingsService.BannerRequest request,
            @RequestPart("image") MultipartFile image,
            @RequestPart(value = "mobileImage", required = false) MultipartFile mobileImage) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Banner created", cmsService.createBanner(request, image, mobileImage)));
    }

    @PutMapping(value = "/api/v1/admin/cms/banners/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<ApiResponse<CmsAndSettingsService.BannerDto>> updateBanner(
            @PathVariable Long id,
            @RequestPart("banner") @Valid CmsAndSettingsService.BannerRequest request,
            @RequestPart(value = "image", required = false) MultipartFile image,
            @RequestPart(value = "mobileImage", required = false) MultipartFile mobileImage) {
        return ResponseEntity.ok(ApiResponse.ok("Banner updated",
                cmsService.updateBanner(id, request, image, mobileImage)));
    }

    @DeleteMapping("/api/v1/admin/cms/banners/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<ApiResponse<Void>> deleteBanner(@PathVariable Long id) {
        cmsService.deleteBanner(id);
        return ResponseEntity.ok(ApiResponse.okMessage("Banner deleted"));
    }

    @GetMapping("/api/v1/admin/cms/sections")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<ApiResponse<List<HomepageSection>>> listSections() {
        return ResponseEntity.ok(ApiResponse.ok(cmsService.listAllSections()));
    }

    @PutMapping("/api/v1/admin/cms/sections/{sectionKey}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<ApiResponse<HomepageSection>> updateSection(
            @PathVariable String sectionKey,
            @Valid @RequestBody CmsAndSettingsService.SectionUpdateRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Section updated", cmsService.updateSection(sectionKey, request)));
    }

    @GetMapping("/api/v1/admin/settings")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<ApiResponse<CmsAndSettingsService.AdminSettingsDto>> getAdminSettings() {
        return ResponseEntity.ok(ApiResponse.ok(cmsService.getAdminSettings()));
    }

    @PutMapping("/api/v1/admin/settings")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<ApiResponse<CmsAndSettingsService.AdminSettingsDto>> updateSettings(
            @RequestBody Map<String, String> updates) {
        return ResponseEntity.ok(ApiResponse.ok("Settings saved", cmsService.updateSettings(updates)));
    }

    @PostMapping(value = "/api/v1/admin/settings/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, String>>> uploadLogo(@RequestPart("file") MultipartFile file) {
        return ResponseEntity.ok(ApiResponse.ok("Store logo updated",
                Map.of("logoUrl", cmsService.uploadStoreLogo(file))));
    }
}
