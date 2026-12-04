package com.jobplatform.repository;

import com.jobplatform.model.ChatSession;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface ChatSessionRepository extends MongoRepository<ChatSession, String> {

    /** Always look sessions up with the owner, so one user can never read another user's chat. */
    Optional<ChatSession> findByIdAndUserId(String id, String userId);

    long deleteByIdAndUserId(String id, String userId);
}
