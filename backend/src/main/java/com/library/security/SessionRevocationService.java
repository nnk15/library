package com.library.security;

import com.library.user.User;
import com.library.user.UserRepository;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Revokes all active sessions for a user safely without race conditions (BR-14):
 * 1. Locks user row and increments auth_revision inside the DB transaction (instant rejection).
 * 2. Deletes all Spring Session JDBC records indexed by PRINCIPAL_NAME = userId after commit.
 */
@Service
public class SessionRevocationService {

    private static final Logger log = LoggerFactory.getLogger(SessionRevocationService.class);

    private final UserRepository userRepository;
    private final ObjectProvider<FindByIndexNameSessionRepository<? extends Session>> sessionRepoProvider;

    public SessionRevocationService(
        UserRepository userRepository,
        ObjectProvider<FindByIndexNameSessionRepository<? extends Session>> sessionRepoProvider
    ) {
        this.userRepository = userRepository;
        this.sessionRepoProvider = sessionRepoProvider;
    }

    @Transactional
    public void incrementRevisionAndRevokeAll(UUID userId) {
        User user = userRepository.findByIdForUpdate(userId)
            .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));
        user.incrementAuthRevision();
        userRepository.save(user);
        scheduleSessionCleanup(userId);
    }

    public void scheduleSessionCleanup(UUID userId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deleteAllSessionsForPrincipal(userId.toString());
                }
            });
        } else {
            deleteAllSessionsForPrincipal(userId.toString());
        }
    }

    public void deleteAllSessionsForPrincipal(String principalUuid) {
        FindByIndexNameSessionRepository<? extends Session> repo = sessionRepoProvider.getIfAvailable();
        if (repo == null) {
            return;
        }
        try {
            Map<String, ? extends Session> sessions = repo.findByPrincipalName(principalUuid);
            for (String sessionId : sessions.keySet()) {
                repo.deleteById(sessionId);
            }
        } catch (Exception ex) {
            // auth_revision already guarantees old sessions are rejected even if cleanup fails
            log.warn("Failed to delete sessions for principal {}: {}", principalUuid, ex.getMessage());
        }
    }
}
