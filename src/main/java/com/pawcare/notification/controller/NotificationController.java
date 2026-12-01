package com.pawcare.notification.controller;

import com.pawcare.notification.dto.NotificationDto;
import com.pawcare.notification.entity.NotificationStatus;
import com.pawcare.notification.service.NotificationService;
import com.pawcare.security.CustomUserDetails;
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
@RequestMapping("/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public String listNotifications(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @RequestParam(name = "status", required = false) NotificationStatus status,
            Model model
    ) {
        List<NotificationDto> notifications = notificationService.listMyNotifications(currentUser.getUserId(), status);
        long unreadCount = notificationService.countUnread(currentUser.getUserId());

        model.addAttribute("pageTitle", "Thông báo của tôi – PawCare");
        model.addAttribute("notifications", notifications);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("unreadCount", unreadCount);
        return "notification/list";
    }

    @GetMapping("/{id}")
    public String viewNotificationDetail(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            Model model
    ) {
        NotificationDto notification = notificationService.getNotificationDetailAndMarkRead(
                currentUser.getUserId(), id
        );
        model.addAttribute("pageTitle", notification.title() + " – Thông báo – PawCare");
        model.addAttribute("notification", notification);
        return "notification/detail";
    }

    @PostMapping("/{id}/read")
    public String markAsRead(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        notificationService.markAsRead(currentUser.getUserId(), id);
        redirectAttributes.addFlashAttribute("successMessage", "Đã đánh dấu thông báo là đã đọc.");
        return "redirect:/notifications";
    }

    @PostMapping("/read-all")
    public String markAllAsRead(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        int updated = notificationService.markAllAsRead(currentUser.getUserId());
        if (updated > 0) {
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã đánh dấu " + updated + " thông báo là đã đọc.");
        } else {
            redirectAttributes.addFlashAttribute("warningMessage", "Không có thông báo chưa đọc nào.");
        }
        return "redirect:/notifications";
    }
}
