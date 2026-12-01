package com.pawcare.notification.controller;

import com.pawcare.notification.service.NotificationService;
import com.pawcare.security.CustomUserDetails;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class NotificationBadgeAdvice {

    private final NotificationService notificationService;

    public NotificationBadgeAdvice(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @ModelAttribute("unreadNotificationCount")
    public long unreadNotificationCount(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof CustomUserDetails details) {
            return notificationService.countUnread(details.getUserId());
        }
        return 0L;
    }
}
