package com.jobplatform.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

/** One conversation between a seeker and the chat agent. */
@Document(collection = "chat_sessions")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatSession {

    @Id
    private String id;

    @Indexed
    private String userId;

    /** First question, shortened. */
    private String title;

    /**
     * The model's raw messages as JSON strings, including tool calls and thought signatures.
     * Stored as strings so Mongo never has to accept odd field names. Never sent to the browser.
     */
    private List<String> messages;

    /** Visible conversation for the rule-based chat. Older sessions only have "messages". */
    private List<ChatTurn> turns;

    private ChatState state;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;
}
