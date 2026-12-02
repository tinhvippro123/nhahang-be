package vn.thanhtinh.restaurant.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.thanhtinh.restaurant.dto.ReportDtos.DashboardResponse;
import vn.thanhtinh.restaurant.dto.ReportDtos.ReportSummaryResponse;
import vn.thanhtinh.restaurant.service.ReportService;

@RestController
@RequestMapping("/api/reports")
@PreAuthorize("hasRole('ADMIN')")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/dashboard")
    public DashboardResponse dashboard() {
        return reportService.dashboard();
    }

    @GetMapping("/summary")
    public ReportSummaryResponse summary(@RequestParam String from, @RequestParam String to) {
        return reportService.summary(from, to);
    }
}
