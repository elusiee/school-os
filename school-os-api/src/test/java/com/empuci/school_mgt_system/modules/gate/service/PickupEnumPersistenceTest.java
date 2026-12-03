package com.empuci.school_mgt_system.modules.gate.service;

import com.empuci.school_mgt_system.modules.gate.entity.PickupAuthorization;
import com.empuci.school_mgt_system.modules.gate.entity.PickupCredential;
import com.empuci.school_mgt_system.modules.gate.entity.PickupReleaseRecord;
import com.empuci.school_mgt_system.modules.gate.enums.*;
import com.empuci.school_mgt_system.modules.gate.repository.PickupAuthorizationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.PickupCredentialRepository;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Lock;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PickupEnumPersistenceTest {

    @Test
    void pickupEnumsMatchDatabaseCheckConstraintsAndPersistAsNames() throws NoSuchFieldException {
        assertThat(names(PickupAuthorizationType.values())).containsExactly("SELF", "DELEGATED");
        assertThat(names(PickupAuthorizationStatus.values()))
                .containsExactly("ACTIVE", "COMPLETED", "CANCELLED", "EXPIRED");
        assertThat(names(PickupCredentialType.values())).containsExactly("PICKUP_CODE", "PICKUP_QR");
        assertThat(names(PickupCredentialStatus.values()))
                .containsExactly("ACTIVE", "REVOKED", "CONSUMED", "EXPIRED");
        assertThat(names(PickupReleaseMethod.values()))
                .containsExactly("PICKUP_CODE", "PICKUP_QR", "STAFF_OVERRIDE");
        assertThat(names(PickupReleaseStatus.values())).containsExactly("COMPLETED", "EXCEPTIONAL");

        assertStringEnumField(PickupAuthorization.class, "authorizationType", PickupAuthorizationType.class);
        assertStringEnumField(PickupAuthorization.class, "authorizationStatus", PickupAuthorizationStatus.class);
        assertStringEnumField(PickupCredential.class, "credentialType", PickupCredentialType.class);
        assertStringEnumField(PickupCredential.class, "status", PickupCredentialStatus.class);
        assertStringEnumField(PickupReleaseRecord.class, "releaseMethod", PickupReleaseMethod.class);
        assertStringEnumField(PickupReleaseRecord.class, "status", PickupReleaseStatus.class);
    }

    @Test
    void credentialAndAuthorizationOperationsRemainPessimisticallyLocked() throws NoSuchMethodException {
        assertLockMode(PickupAuthorizationRepository.class, "findForUpdate", LockModeType.PESSIMISTIC_WRITE);
        assertLockMode(PickupCredentialRepository.class, "findForUpdate", LockModeType.PESSIMISTIC_WRITE);
    }

    private List<String> names(Enum<?>[] values) {
        return Arrays.stream(values).map(Enum::name).toList();
    }

    private void assertStringEnumField(Class<?> entityType, String fieldName, Class<?> enumType)
            throws NoSuchFieldException {
        Field field = entityType.getDeclaredField(fieldName);
        assertThat(field.getType()).isEqualTo(enumType);
        assertThat(field.getAnnotation(Enumerated.class).value()).isEqualTo(EnumType.STRING);
    }

    private void assertLockMode(Class<?> repositoryType, String methodName, LockModeType expected)
            throws NoSuchMethodException {
        java.lang.reflect.Method method = Arrays.stream(repositoryType.getMethods())
                .filter(candidate -> candidate.getName().equals(methodName))
                .findFirst()
                .orElseThrow(NoSuchMethodException::new);
        assertThat(method.getAnnotation(Lock.class).value()).isEqualTo(expected);
    }
}
