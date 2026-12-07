package com.library.security;

import com.library.user.User;
import com.library.user.UserRole;
import com.library.user.UserStatus;
import java.io.Serial;
import java.io.Serializable;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * Serializable security principal stored in Spring Session JDBC.
 * getUsername() returns the stable User UUID string so SPRING_SESSION.PRINCIPAL_NAME
 * can reliably index and revoke all active sessions for a user (BR-14).
 */
public class LibraryUserPrincipal implements UserDetails, CredentialsContainer, Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private final UUID id;
    private final String email;
    private final String displayName;
    private final UserRole role;
    private final UserStatus status;
    private final long authRevision;
    private final boolean emailVerificationRequired;
    private String passwordHash;

    public LibraryUserPrincipal(
        UUID id,
        String email,
        String displayName,
        UserRole role,
        UserStatus status,
        long authRevision,
        String passwordHash,
        boolean emailVerificationRequired
    ) {
        this.id = id;
        this.email = email;
        this.displayName = displayName;
        this.role = role;
        this.status = status;
        this.authRevision = authRevision;
        this.passwordHash = passwordHash;
        this.emailVerificationRequired = emailVerificationRequired;
    }

    public static LibraryUserPrincipal from(User user) {
        return new LibraryUserPrincipal(
            user.getId(),
            user.getEmail(),
            user.getDisplayName(),
            user.getRole(),
            user.getStatus(),
            user.getAuthRevision(),
            user.getPasswordHash(),
            user.needsEmailVerification()
        );
    }

    public UUID getId() { return id; }
    public String getEmail() { return email; }
    public String getDisplayName() { return displayName; }
    public UserRole getRole() { return role; }
    public UserStatus getStatus() { return status; }
    public long getAuthRevision() { return authRevision; }
    public boolean needsEmailVerification() { return emailVerificationRequired; }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        String authority = role == UserRole.ADMIN ? "ROLE_ADMIN" : "ROLE_READER";
        return List.of(new SimpleGrantedAuthority(authority));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    /**
     * Stable UUID string used by Spring Session JDBC PRINCIPAL_NAME index.
     */
    @Override
    public String getUsername() {
        return id.toString();
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return status == UserStatus.ACTIVE;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return status == UserStatus.ACTIVE;
    }

    @Override
    public void eraseCredentials() {
        this.passwordHash = null;
    }
}
