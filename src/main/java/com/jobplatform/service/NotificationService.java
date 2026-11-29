package com.jobplatform.service;

import com.jobplatform.dto.response.NotificationResponse;
import com.jobplatform.model.NotificationType;

import java.util.List;

public interface NotificationService {

    void send(String userId, NotificationType type, String message, String relatedId, String link);

    List<NotificationResponse> getForUser(String userId);

    long getUnreadCount(String userId);

    void markRead(String notificationId, String userId);

    void markAllRead(String userId);
}