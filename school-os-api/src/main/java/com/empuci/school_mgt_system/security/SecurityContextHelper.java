package com.empuci.school_mgt_system.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.UUID;

@Component
@Slf4j
@RequiredArgsConstructor
public class SecurityContextHelper {

    public AuthenticatedUser getAuthenticatedUser() {

        Authentication authentication =
                SecurityContextHolder
                        .getContext()
                        .getAuthentication();

        if (authentication == null ||
                !authentication.isAuthenticated()) {
            return null;
        }

        Object principal =
                authentication.getPrincipal();

        if (principal instanceof AuthenticatedUser user) {
            return user;
        }

        return null;
    }

    public UUID getAuthenticatedUserId() {

        Authentication authentication =
                SecurityContextHolder
                        .getContext()
                        .getAuthentication();

        if (authentication == null ||
                !authentication.isAuthenticated()) {
            return null;
        }

        Object principal =
                authentication.getPrincipal();

        if (principal instanceof AuthenticatedUser user) {
            return user.userId();
        }

        return null;
    }

    public UUID getAuthenticatedOrganizationId() {

        Authentication authentication =
                SecurityContextHolder
                        .getContext()
                        .getAuthentication();

        if (authentication == null ||
                !authentication.isAuthenticated()) {
            return null;
        }

        Object principal =
                authentication.getPrincipal();

        if (principal instanceof AuthenticatedUser user) {
            return user.organizationId();
        }

        return null;
    }

    public String getAuthenticatedEmail() {

        AuthenticatedUser user =
                getAuthenticatedUser();

        return user != null
                ? user.email()
                : null;
    }

    public boolean hasAuthority(String permission) {

        Authentication authentication =
                SecurityContextHolder
                        .getContext()
                        .getAuthentication();

        return authentication != null
                && authentication.getAuthorities()
                .stream()
                .anyMatch(a ->
                        Objects.equals(a.getAuthority(), permission)
                );
    }
}