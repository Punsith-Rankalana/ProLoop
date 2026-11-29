package com.jobplatform.dto.response;

import com.jobplatform.model.NotificationType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class NotificationResponse {
    private String id;
    private NotificationType type;
    private String message;
    private String relatedId;
    private String link;
    private boolean read;
    private Instant createdAt;
}