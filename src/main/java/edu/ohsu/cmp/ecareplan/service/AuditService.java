package edu.ohsu.cmp.ecareplan.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import edu.ohsu.cmp.ecareplan.entity.AuditData;
import edu.ohsu.cmp.ecareplan.entity.User;
import edu.ohsu.cmp.ecareplan.model.AuditSeverity;
import edu.ohsu.cmp.ecareplan.repository.AuditDataRepository;
import edu.ohsu.cmp.ecareplan.util.logging.LogRedactor;
import edu.ohsu.cmp.ecareplan.workspace.UserWorkspace;
import edu.ohsu.cmp.ecareplan.workspace.UserWorkspaceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Service
public class AuditService {
    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Autowired
    private UserWorkspaceService userWorkspaceService;

    @Autowired
    private AuditDataRepository repository;

    private final Cache<String, Long> sessionUserIdCache;

    public AuditService() {
        sessionUserIdCache = Caffeine.newBuilder()
                .expireAfterWrite(6, TimeUnit.HOURS)
                .build();
    }

    public List<AuditData> getAuditDataForUser(User user, String sessionId, Collection<String> eventsToInclude,
                                               Date fromDate, Date toDate) {
        return repository.getAuditDataForUser(user.getId(), sessionId, eventsToInclude, fromDate, toDate);
    }

    public void doAudit(String sessionId, AuditSeverity severity, String event) {
        Long userId = getSessionUserId(sessionId);
        if (userId != null) {
            doAudit(userId, sessionId, severity, event, null);

        } else {
            logger.warn("attempted to generate audit for nonexistent session " + sessionId + ": severity=" + severity +
                    ", event=" + event);
        }
    }

    public void doAudit(String sessionId, AuditSeverity severity, String event, String details) {
        Long userId = getSessionUserId(sessionId);
        if (userId != null) {
            doAudit(userId, sessionId, severity, event, details);

        } else {
            logger.warn("attempted to generate audit for nonexistent session " + sessionId + ": severity=" + severity +
                    ", event=" + event + ", details=" + details);
        }
    }

    public void doAudit(User user, String sessionId, AuditSeverity severity, String event) {
        doAudit(user, sessionId, severity, event, null);
    }

    public void doAudit(User user, String sessionId, AuditSeverity severity, String event, String details) {
        doAudit(user.getId(), sessionId, severity, event, details);
    }

    private void doAudit(Long userId, String sessionId, AuditSeverity severity, String event, String details) {
        setSessionUserId(sessionId, userId);

        AuditData auditData = new AuditData(
                userId,
                sessionId,
                severity,
                event,
                LogRedactor.redact(details)
        );

        try {
            repository.save(auditData);

        } catch (Exception e) {
            logger.error("caught " + e.getClass().getName() + " attempting to create " + auditData + " - " + e.getMessage(), e);
        }
    }

    private Long getSessionUserId(String sessionId) {
        return sessionUserIdCache.get(sessionId, s -> {
            UserWorkspace userWorkspace = userWorkspaceService.get(sessionId);
            return userWorkspace == null ?
                    null :
                    userWorkspace.getUser().getId();
        });
    }

    private Long setSessionUserId(String sessionId, Long userId) {
        return sessionUserIdCache.get(sessionId, s -> userId);
    }
}
