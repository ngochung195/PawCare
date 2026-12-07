package com.pawcare.organization.controller;

import com.pawcare.admin.dto.AdminAuditLogDto;
import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;
import com.pawcare.admin.service.AdminAuditLogService;
import com.pawcare.common.exception.AccessDeniedOrganizationException;
import com.pawcare.security.ActiveOrganizationResolver;
import com.pawcare.security.CustomUserDetails;
import com.pawcare.security.OrganizationContext;
import jakarta.servlet.http.HttpSession;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Organization-scoped immutable Audit Log viewer for Pet Shop / Organization Owners & Managers
 * holding AUDIT_VIEW permission. Strictly isolates data to the active Organization.
 */
@Controller
@RequestMapping("/shop/audit-logs")
public class ShopAuditLogController {

    private final AdminAuditLogService auditLogService;
    private final ActiveOrganizationResolver activeOrganizationResolver;

    public ShopAuditLogController(
            AdminAuditLogService auditLogService,
            ActiveOrganizationResolver activeOrganizationResolver
    ) {
        this.auditLogService = auditLogService;
        this.activeOrganizationResolver = activeOrganizationResolver;
    }

    @GetMapping
    public String listOrganizationAuditLogs(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "actor", required = false) String actor,
            @RequestParam(name = "action", required = false) AuditAction action,
            @RequestParam(name = "targetType", required = false) String targetType,
            @RequestParam(name = "result", required = false) AuditResult result,
            @RequestParam(name = "fromDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(name = "toDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "15") int size,
            Model model
    ) {
        OrganizationContext org = resolveActiveOrganization(currentUser, session);
        Page<AdminAuditLogDto> logsPage = auditLogService.searchOrganizationLogs(
                currentUser.getUserId(),
                org.organizationId(),
                actor,
                action,
                targetType,
                result,
                fromDate,
                toDate,
                page,
                size
        );

        model.addAttribute("pageTitle", "Nhật ký kiểm toán – " + org.organizationName());
        model.addAttribute("organizationName", org.organizationName());
        model.addAttribute("logsPage", logsPage);
        model.addAttribute("logs", logsPage.getContent());
        model.addAttribute("actor", actor == null ? "" : actor);
        model.addAttribute("selectedAction", action);
        Map<String, String> targetTypeOptions = new LinkedHashMap<>();
        for (String tt : auditLogService.listOrganizationTargetTypes(currentUser.getUserId(), org.organizationId())) {
            targetTypeOptions.put(tt, AdminAuditLogDto.targetTypeDisplayName(tt));
        }
        model.addAttribute("selectedTargetType", targetType == null ? "" : targetType.trim());
        model.addAttribute("targetTypeOptions", targetTypeOptions);
        model.addAttribute("selectedResult", result);
        model.addAttribute("fromDate", fromDate);
        model.addAttribute("toDate", toDate);
        model.addAttribute("actionOptions", AuditAction.values());
        model.addAttribute("resultOptions", AuditResult.values());
        return "shop/audit-logs";
    }

    @GetMapping("/{id}")
    public String viewOrganizationAuditLogDetail(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @PathVariable Long id,
            Model model
    ) {
        OrganizationContext org = resolveActiveOrganization(currentUser, session);
        AdminAuditLogDto logDetail = auditLogService.getOrganizationLogDetail(
                currentUser.getUserId(), org.organizationId(), id
        );

        model.addAttribute("pageTitle", "Chi tiết kiểm toán #" + logDetail.id() + " – " + org.organizationName());
        model.addAttribute("organizationName", org.organizationName());
        model.addAttribute("log", logDetail);
        return "shop/audit-log-detail";
    }

    private OrganizationContext resolveActiveOrganization(CustomUserDetails currentUser, HttpSession session) {
        if (currentUser == null) {
            throw new AccessDeniedOrganizationException("Vui lòng đăng nhập để xem nhật ký hoạt động.");
        }
        return activeOrganizationResolver.resolve(currentUser.getUserId(), session)
                .filter(OrganizationContext::isPetShop)
                .orElseThrow(() -> new AccessDeniedOrganizationException(
                        "Vui lòng chọn không gian làm việc Tổ chức / Cửa hàng để xem nhật ký kiểm toán."
                ));
    }
}
