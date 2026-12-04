package com.pawcare.journal.controller;

import com.pawcare.appointment.entity.AppointmentStatus;
import com.pawcare.catalog.dto.CatalogItemDto;
import com.pawcare.catalog.service.CareTaskCatalogService;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.employee.dto.EmployeeSummaryDto;
import com.pawcare.journal.dto.CareJournalDetailDto;
import com.pawcare.journal.dto.CareJournalEntrySummaryDto;
import com.pawcare.journal.dto.PetCareHistoryDto;
import com.pawcare.journal.service.CareJournalService;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.security.ActiveOrganizationResolver;
import com.pawcare.security.CustomUserDetails;
import com.pawcare.security.OrganizationAccessGuard;
import com.pawcare.security.OrganizationContext;
import com.pawcare.shift.service.ShiftService;
import jakarta.servlet.http.HttpSession;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Controller
@RequestMapping("/shop/journal")
public class CareJournalController {

    private final CareJournalService careJournalService;
    private final CareTaskCatalogService catalogService;
    private final ShiftService shiftService;
    private final ActiveOrganizationResolver activeOrganizationResolver;
    private final OrganizationAccessGuard organizationAccessGuard;

    public CareJournalController(
            CareJournalService careJournalService,
            CareTaskCatalogService catalogService,
            ShiftService shiftService,
            ActiveOrganizationResolver activeOrganizationResolver,
            OrganizationAccessGuard organizationAccessGuard
    ) {
        this.careJournalService = careJournalService;
        this.catalogService = catalogService;
        this.shiftService = shiftService;
        this.activeOrganizationResolver = activeOrganizationResolver;
        this.organizationAccessGuard = organizationAccessGuard;
    }

    @GetMapping
    public String listJournal(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "fromDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(name = "toDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(name = "catalogId", required = false) Long catalogId,
            @RequestParam(name = "employeeId", required = false) Long employeeId,
            @RequestParam(name = "status", required = false) AppointmentStatus status,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = shopOpt.get();

        List<CareJournalEntrySummaryDto> entries = careJournalService.searchJournal(
                currentUser.getUserId(), shop.organizationId(), fromDate, toDate, catalogId, employeeId, status, null
        );
        List<CatalogItemDto> catalogOptions = loadCatalogOptions(currentUser.getUserId(), shop.organizationId());
        List<EmployeeSummaryDto> employeeOptions = loadEmployeeOptions(currentUser.getUserId(), shop.organizationId());

        model.addAttribute("pageTitle", "Nhật ký chăm sóc – " + shop.organizationName() + " – PawCare");
        model.addAttribute("workspace", shop);
        model.addAttribute("entries", entries);
        model.addAttribute("fromDate", fromDate);
        model.addAttribute("toDate", toDate);
        model.addAttribute("selectedCatalogId", catalogId);
        model.addAttribute("selectedEmployeeId", employeeId);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("statuses", AppointmentStatus.values());
        model.addAttribute("catalogOptions", catalogOptions);
        model.addAttribute("employeeOptions", employeeOptions);
        return "journal/list";
    }

    @GetMapping("/{appointmentId}")
    public String viewJournalDetail(
            @PathVariable Long appointmentId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = shopOpt.get();

        try {
            CareJournalDetailDto journal = careJournalService.getJournalDetail(
                    currentUser.getUserId(), shop.organizationId(), appointmentId
            );
            model.addAttribute("pageTitle", "Nhật ký chăm sóc #" + appointmentId + " – PawCare");
            model.addAttribute("workspace", shop);
            model.addAttribute("journal", journal);
            return "journal/detail";
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/shop/journal";
        }
    }

    @GetMapping("/pets/{petId}")
    public String viewPetCareHistory(
            @PathVariable Long petId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "catalogId", required = false) Long catalogId,
            @RequestParam(name = "status", required = false) AppointmentStatus status,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = shopOpt.get();

        PetCareHistoryDto history = careJournalService.getPetCareHistory(
                currentUser.getUserId(), shop.organizationId(), petId, catalogId, status
        );
        List<CatalogItemDto> catalogOptions = loadCatalogOptions(currentUser.getUserId(), shop.organizationId());

        model.addAttribute("pageTitle", "Lịch sử chăm sóc " + history.petName() + " – PawCare");
        model.addAttribute("workspace", shop);
        model.addAttribute("history", history);
        model.addAttribute("selectedCatalogId", catalogId);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("statuses", AppointmentStatus.values());
        model.addAttribute("catalogOptions", catalogOptions);
        return "journal/pet-history";
    }

    private List<CatalogItemDto> loadCatalogOptions(Long userId, Long orgId) {
        if (!organizationAccessGuard.hasPermission(userId, orgId, PermissionMatrix.CATALOG_VIEW)) {
            return List.of();
        }
        return catalogService.searchCatalog(userId, orgId, "ALL", null, null);
    }

    private List<EmployeeSummaryDto> loadEmployeeOptions(Long userId, Long orgId) {
        if (!organizationAccessGuard.hasPermission(userId, orgId, PermissionMatrix.SHIFT_VIEW)) {
            return List.of();
        }
        return shiftService.listEmployeesForScheduleFilter(userId, orgId);
    }

    private Optional<OrganizationContext> resolvePetShopOrRedirect(
            Long userId,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> ctxOpt = activeOrganizationResolver.resolve(userId, session);
        if (ctxOpt.isEmpty() || !ctxOpt.get().isPetShop()) {
            redirectAttributes.addFlashAttribute(
                    "warningMessage",
                    "Nhật ký chăm sóc Pet Shop chỉ khả dụng khi bạn đang làm việc tại một cửa hàng thú cưng."
            );
            return Optional.empty();
        }
        return ctxOpt;
    }
}
