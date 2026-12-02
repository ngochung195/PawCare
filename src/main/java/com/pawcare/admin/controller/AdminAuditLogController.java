package com.pawcare.admin.controller;

import com.pawcare.admin.dto.AdminAuditLogDto;
import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;
import com.pawcare.admin.service.AdminAuditLogService;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;

@Controller
@RequestMapping("/admin/audit-logs")
@PreAuthorize("hasRole('ADMIN')")
public class AdminAuditLogController {

    private final AdminAuditLogService auditLogService;

    public AdminAuditLogController(AdminAuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    @GetMapping
    public String listAuditLogs(
            @RequestParam(name = "actor", required = false) String actor,
            @RequestParam(name = "action", required = false) AuditAction action,
            @RequestParam(name = "result", required = false) AuditResult result,
            @RequestParam(name = "fromDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(name = "toDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "15") int size,
            Model model
    ) {
        Page<AdminAuditLogDto> logsPage = auditLogService.searchLogs(
                actor, action, result, fromDate, toDate, page, size
        );

        model.addAttribute("pageTitle", "Nhật ký hoạt động – PawCare Admin");
        model.addAttribute("logsPage", logsPage);
        model.addAttribute("logs", logsPage.getContent());
        model.addAttribute("actor", actor == null ? "" : actor);
        model.addAttribute("selectedAction", action);
        model.addAttribute("selectedResult", result);
        model.addAttribute("fromDate", fromDate);
        model.addAttribute("toDate", toDate);
        model.addAttribute("actionOptions", AuditAction.values());
        model.addAttribute("resultOptions", AuditResult.values());
        return "admin/audit-logs";
    }

    @GetMapping("/{id}")
    public String viewAuditLogDetail(@PathVariable Long id, Model model) {
        AdminAuditLogDto logDetail = auditLogService.getLogDetail(id);
        model.addAttribute("pageTitle", "Chi tiết nhật ký #" + logDetail.id() + " – PawCare Admin");
        model.addAttribute("log", logDetail);
        return "admin/audit-log-detail";
    }
}
