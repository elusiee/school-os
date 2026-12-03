package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformUserDetailResponse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlatformUserManagerServiceTest {

    @Mock private EntityManager schoolEntityManager;
    @Mock private Query query;

    private PlatformUserManagerService service() {
        return new PlatformUserManagerService(schoolEntityManager);
    }

    @Test
    void verifyEmailSetsTimestampAndConsumesOutstandingTokens() {
        Query tokenQuery = org.mockito.Mockito.mock(Query.class);
        when(schoolEntityManager.createNativeQuery(anyString())).thenReturn(query, tokenQuery);
        when(query.setParameter(anyString(), any())).thenReturn(query);
        when(tokenQuery.setParameter(anyString(), any())).thenReturn(tokenQuery);
        when(query.executeUpdate()).thenReturn(1);
        when(tokenQuery.executeUpdate()).thenReturn(0);

        service().verifyEmail(UUID.randomUUID());

        verify(query, times(1)).executeUpdate();
        verify(tokenQuery, times(1)).executeUpdate();
    }

    @Test
    void resetTwoFactorDeletesChallengesCodesAndConfiguration() {
        Query countQuery = org.mockito.Mockito.mock(Query.class);
        Query codesQuery = org.mockito.Mockito.mock(Query.class);
        Query authQuery = org.mockito.Mockito.mock(Query.class);
        when(schoolEntityManager.createNativeQuery(anyString())).thenReturn(query, countQuery, codesQuery, authQuery);
        when(query.setParameter(anyString(), any())).thenReturn(query);
        when(countQuery.setParameter(anyString(), any())).thenReturn(countQuery);
        when(codesQuery.setParameter(anyString(), any())).thenReturn(codesQuery);
        when(authQuery.setParameter(anyString(), any())).thenReturn(authQuery);
        when(query.executeUpdate()).thenReturn(0);
        when(countQuery.getSingleResult()).thenReturn(1L);
        when(codesQuery.executeUpdate()).thenReturn(3);
        when(authQuery.executeUpdate()).thenReturn(1);

        service().resetTwoFactor(UUID.randomUUID());

        verify(query).executeUpdate();
        verify(codesQuery).executeUpdate();
        verify(authQuery).executeUpdate();
    }

    @Test
    void userProjectionIncludesVerificationAndTwoFactorFlags() {
        UUID id = UUID.randomUUID(), orgId = UUID.randomUUID();
        when(schoolEntityManager.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter(anyString(), any())).thenReturn(query);
        when(query.getResultList()).thenReturn(List.<Object[]>of(
                new Object[]{id, orgId, "Ada", "Obi", "ada@example.test", "123", true, true, false}
        ));

        PlatformUserDetailResponse response = service().getUserById(id);

        assertThat(response.emailVerified()).isTrue();
        assertThat(response.twoFactorEnabled()).isFalse();
        assertThat(response.isActive()).isTrue();
    }
}
