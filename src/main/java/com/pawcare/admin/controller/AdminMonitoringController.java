package com.pawcare.admin.controller;

import com.pawcare.admin.dto.SystemMonitoringDto;
import com.pawcare.admin.service.AdminMonitoringService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

@Controller
@RequestMapping("/admin/monitoring")
@PreAuthorize("hasRole('ADMIN')")
public class AdminMonitoringController {

    private final AdminMonitoringService monitoringService;

    public AdminMonitoringController(AdminMonitoringService monitoringService) {
        this.monitoringService = monitoringService;
    }

    @GetMapping
    public String viewMonitoring(Model model) {
        SystemMonitoringDto health = monitoringService.getSystemHealth();
        model.addAttribute("pageTitle", "Giám sát hệ thống – PawCare Admin");
        model.addAttribute("health", health);
        return "admin/monitoring";
    }

    @GetMapping("/health")
    @ResponseBody
    public SystemMonitoringDto getHealthJson() {
        return monitoringService.getSystemHealth();
    }
}
