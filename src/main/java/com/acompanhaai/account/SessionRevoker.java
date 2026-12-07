package com.acompanhaai.account;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SessionRevoker {

    private final RefreshSessionRepository sessions;

    public SessionRevoker(RefreshSessionRepository sessions) {
        this.sessions = sessions;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeFamily(UUID familyId) {
        sessions.revokeFamily(familyId);
    }
}
