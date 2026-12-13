package com.empuci.school_mgt_system.modules.admin.service.websitecms;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guards the multi-datasource transaction-manager wiring for CMS services.
 *
 * Root cause: admin CMS repositories are bound to adminTransactionManager
 * (AdminDataSourceConfig). CMS services previously used plain @Transactional
 * (default/primary = schoolTransactionManager), so modifying admin-repo queries
 * executed with no active admin Hibernate transaction ("No active transaction
 * for update or delete query"). Every @Transactional on CMS services must
 * target adminTransactionManager.
 */
class CmsServiceTransactionManagerTest {

    private static final String ADMIN_TM = "adminTransactionManager";

    @Test
    void cmsPageService_allTransactionalMethods_useAdminTransactionManager() {
        assertAllTransactionalUseAdminTm(CmsPageService.class);
    }

    @Test
    void allWebsiteCmsServices_useAdminTransactionManager() {
        List<Class<?>> services = List.of(
                CmsPageService.class,
                CmsMediaService.class,
                CmsNavService.class,
                CmsSettingsService.class,
                CmsAuditService.class,
                CmsContactOutboxService.class,
                CmsContactService.class
        );
        for (Class<?> svc : services) {
            assertAllTransactionalUseAdminTm(svc);
        }
    }

    private void assertAllTransactionalUseAdminTm(Class<?> serviceClass) {
        List<Method> transactionalMethods = Arrays.stream(serviceClass.getDeclaredMethods())
                .filter(m -> m.isAnnotationPresent(Transactional.class))
                .toList();
        assertThat(transactionalMethods)
                .as("%s should have @Transactional methods", serviceClass.getSimpleName())
                .isNotEmpty();

        for (Method m : transactionalMethods) {
            Transactional tx = m.getAnnotation(Transactional.class);
            String tm = tx.transactionManager().isEmpty() ? tx.value() : tx.transactionManager();
            assertThat(tm)
                    .as("%s.%s must use adminTransactionManager", serviceClass.getSimpleName(), m.getName())
                    .isEqualTo(ADMIN_TM);
        }
    }
}
