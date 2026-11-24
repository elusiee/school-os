package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.security.JwtService;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import com.empuci.school_mgt_system.modules.admin.service.PlatformAuditLogService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.NoResultException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/organizations")
@RequiredArgsConstructor
public class PlatformImpersonationController {

    @PersistenceContext(unitName = "schoolEntityManagerFactory")
    private final EntityManager schoolEntityManager;

    private final JwtService schoolJwtService;
    private final PlatformAuditLogService platformAuditLogService;

    @PostMapping("/{id}/impersonate")
    @PreAuthorize("hasAuthority('IMPERSONATION_USE')")
    public ResponseEntity<Map<String, String>> impersonateTenantSuperAdmin(
            @PathVariable UUID id, Authentication authentication, jakarta.servlet.http.HttpServletRequest request) {
        Long organizationCount = ((Number) schoolEntityManager.createNativeQuery(
                        "SELECT COUNT(*) FROM organizations WHERE id = :orgId")
                .setParameter("orgId", id)
                .getSingleResult()).longValue();
        if (organizationCount != 1) {
            throw new NoResultException("Target organization does not exist.");
        }
        // 1. Look up the master user account details directly inside the school tenant database workspace boundary,
        // prioritizing the SCHOOL_OWNER and organization-wide administrators to ensure full permissions and branch access
        Object[] rawUserRow;
        try {
            rawUserRow = (Object[]) schoolEntityManager.createNativeQuery("""
                            SELECT u.id, u.email
                            FROM users u
                            LEFT JOIN user_role_assignments ura ON ura.user_id = u.id AND ura.organization_id = :orgId
                            LEFT JOIN roles r ON ura.role_id = r.id
                            WHERE u.organization_id = :orgId AND u.is_active = true
                            ORDER BY
                                CASE 
                                    WHEN r.name = 'SCHOOL_OWNER' THEN 1
                                    WHEN ura.scope_type = 'ORGANIZATION' THEN 2
                                    WHEN r.name ILIKE '%ADMIN%' THEN 3
                                    ELSE 4
                                END ASC,
                                u.created_at ASC
                            LIMIT 1
                            """)
                    .setParameter("orgId", id)
                    .getSingleResult();
        } catch (NoResultException ex) {
            throw new UsernameNotFoundException("No active master user available to impersonate for this school.", ex);
        }

        if (rawUserRow == null) {
            throw new UsernameNotFoundException("No active master user available to impersonate for this school.");
        }

        UUID userId = (UUID) rawUserRow[0];
        String targetEmail = (String) rawUserRow[1];

        // 2. JwtService only needs id/email/org id, so use plain detached objects.
        //    (getReference() returns lazy proxies that throw LazyInitializationException
        //    because open-in-view=false and there is no active session here.)
        Organization organizationContext = new Organization();
        organizationContext.setId(id);

        User userContext = new User();
        userContext.setId(userId);
        userContext.setEmail(targetEmail);

        // 3. Issue the authentic tenant-scoped token context payload safely signed by your production keys
        AdminAuthenticatedUser admin = (AdminAuthenticatedUser) authentication.getPrincipal();
        String impersonationToken = schoolJwtService.generateImpersonationToken(
                userContext, organizationContext, admin.adminId());
        platformAuditLogService.recordImpersonation(
                admin.adminId(), id, userId, request.getRemoteAddr(), request.getHeader("User-Agent"));

        return ResponseEntity.ok(Map.of(
                "impersonationToken", impersonationToken,
                "targetUserEmail", targetEmail,
                "scope", "TENANT_WORKSPACE"
        ));
    }
}
