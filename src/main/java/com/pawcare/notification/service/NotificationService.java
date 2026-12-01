package com.pawcare.notification.service;

import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.notification.dto.NotificationDto;
import com.pawcare.notification.entity.Notification;
import com.pawcare.notification.entity.NotificationStatus;
import com.pawcare.notification.repository.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final Clock clock;

    public NotificationService(NotificationRepository notificationRepository, Clock clock) {
        this.notificationRepository = notificationRepository;
        this.clock = clock;
    }

    public List<NotificationDto> listMyNotifications(Long userId, NotificationStatus status) {
        return notificationRepository.findByUserIdFiltered(userId, status)
                .stream()
                .map(NotificationDto::from)
                .toList();
    }

    public long countUnread(Long userId) {
        if (userId == null) {
            return 0L;
        }
        return notificationRepository.countByUserIdAndStatus(userId, NotificationStatus.UNREAD);
    }

    @Transactional
    public NotificationDto getNotificationDetailAndMarkRead(Long userId, Long notificationId) {
        Notification notification = findOwnedNotificationOrThrow(userId, notificationId);
        if (notification.getStatus() == NotificationStatus.UNREAD) {
            notification.setStatus(NotificationStatus.READ);
            notification.setReadAt(Instant.now(clock));
            notificationRepository.save(notification);
        }
        return NotificationDto.from(notification);
    }

    @Transactional
    public void markAsRead(Long userId, Long notificationId) {
        Notification notification = findOwnedNotificationOrThrow(userId, notificationId);
        if (notification.getStatus() == NotificationStatus.UNREAD) {
            notification.setStatus(NotificationStatus.READ);
            notification.setReadAt(Instant.now(clock));
            notificationRepository.save(notification);
        }
    }

    @Transactional
    public int markAllAsRead(Long userId) {
        return notificationRepository.markAllAsRead(userId, Instant.now(clock));
    }

    private Notification findOwnedNotificationOrThrow(Long userId, Long notificationId) {
        Notification notification = notificationRepository.findByIdWithDetails(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông báo."));
        if (!notification.getUser().getId().equals(userId)) {
            throw new AccessDeniedHouseholdException("Bạn không có quyền xem hoặc thao tác trên thông báo của người khác.");
        }
        return notification;
    }
}
