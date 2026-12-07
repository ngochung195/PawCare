package com.pawcare.admin.controller;

import com.pawcare.admin.service.AdminRoleService;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.rbac.entity.RoleScope;
import com.pawcare.security.CustomUserDetails;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
@RequestMapping("/admin/roles")
@PreAuthorize("hasRole('ADMIN')")
public class AdminRoleController {

    private final AdminRoleService adminRoleService;

    public AdminRoleController(AdminRoleService adminRoleService) {
        this.adminRoleService = adminRoleService;
    }

    @GetMapping
    public String listRoles(Model model) {
        model.addAttribute("pageTitle", "Quản lý vai trò & quyền hạn – PawCare Admin");
        model.addAttribute("roles", adminRoleService.listAllRoles());
        model.addAttribute("groupedPermissions", adminRoleService.listPermissionsGrouped(null));
        model.addAttribute("scopeOptions", RoleScope.values());
        model.addAttribute("orgTypeOptions", OrganizationType.values());
        return "admin/roles";
    }

    @PostMapping("/create")
    public String createRole(
            @RequestParam("code") String code,
            @RequestParam("name") String name,
            @RequestParam(name = "description", required = false) String description,
            @RequestParam(name = "scope", defaultValue = "ORGANIZATION") RoleScope scope,
            @RequestParam(name = "orgType", required = false) OrganizationType orgType,
            @RequestParam(name = "permissionCodes", required = false) List<String> permissionCodes,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            var created = adminRoleService.createRole(
                    currentUser.getUserId(), code, name, description, scope, orgType, permissionCodes
            );
            redirectAttributes.addFlashAttribute("successMessage", "Đã tạo vai trò \"" + created.getName() + "\" thành công.");
            return "redirect:/admin/roles/" + created.getId();
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/admin/roles";
        }
    }

    @GetMapping("/{id}")
    public String viewRoleDetail(@PathVariable Long id, Model model) {
        AdminRoleService.RoleDetailDto role = adminRoleService.getRoleDetail(id);
        model.addAttribute("pageTitle", role.name() + " – Quản lý vai trò");
        model.addAttribute("role", role);
        model.addAttribute("groupedPermissions",
                adminRoleService.listPermissionsGrouped(role.scope() == RoleScope.ORGANIZATION ? RoleScope.ORGANIZATION : null));
        return "admin/role-detail";
    }

    @PostMapping("/{id}/update")
    public String updateRoleInfo(
            @PathVariable Long id,
            @RequestParam("name") String name,
            @RequestParam(name = "description", required = false) String description,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            adminRoleService.updateRoleInfo(currentUser.getUserId(), id, name, description);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật thông tin vai trò thành công.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/roles/" + id;
    }

    @PostMapping("/{id}/permissions")
    public String updatePermissions(
            @PathVariable Long id,
            @RequestParam(name = "permissionCodes", required = false) List<String> permissionCodes,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            adminRoleService.updateRolePermissions(currentUser.getUserId(), id, permissionCodes);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật danh sách quyền cho vai trò.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/roles/" + id;
    }

    @PostMapping("/{id}/delete")
    public String deleteRole(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            adminRoleService.deleteRole(currentUser.getUserId(), id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa vai trò thành công.");
            return "redirect:/admin/roles";
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/admin/roles/" + id;
        }
    }
}
