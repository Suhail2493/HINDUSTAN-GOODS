package com.store.analytics;

import com.store.common.ApiResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminAnalyticsController {

    private final AnalyticsAndReportsService analyticsService;

    public AdminAnalyticsController(AnalyticsAndReportsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/analytics/overview")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER', 'ORDER_MANAGER')")
    public ResponseEntity<ApiResponse<AnalyticsAndReportsService.DashboardOverviewDto>> overview(
            @RequestParam(defaultValue = "daily") String period) {
        return ResponseEntity.ok(ApiResponse.ok(analyticsService.getOverview(period)));
    }

    @GetMapping("/reports/export")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'ORDER_MANAGER', 'INVENTORY_MANAGER')")
    public ResponseEntity<String> exportReport(@RequestParam(defaultValue = "sales") String type) {
        String csv = analyticsService.exportCsv(type);
        String filename = "report-" + type.toLowerCase().replaceAll("[^a-z0-9-]", "") + ".csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv);
    }
}
