package com.empuci.school_mgt_system.modules.organization.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.modules.organization.dto.request.BranchCreateRequest;
import com.empuci.school_mgt_system.modules.organization.dto.request.BranchUpdateRequest;
import com.empuci.school_mgt_system.modules.organization.dto.request.BrandingConfig;
import com.empuci.school_mgt_system.modules.organization.dto.request.OrganizationUpdateRequest;
import com.empuci.school_mgt_system.modules.organization.dto.response.BranchResponse;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.dto.request.AdmissionConfig;
import com.empuci.school_mgt_system.modules.student.service.AdmissionConfigValidator;
import com.empuci.school_mgt_system.modules.student.service.AdmissionNumberFormat;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.TenantContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.CacheManager;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class OrganizationServiceBranchCodeTest {

    private final UUID organizationId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final ObjectMapper objectMapper = new ObjectMapper();

    private final BranchRepository branchRepository = mock(BranchRepository.class);
    private final OrganizationRepository organizationRepository = mock(OrganizationRepository.class);
    private final OrganizationQueryService organizationQueryService = mock(OrganizationQueryService.class);
    private final CacheManager cacheManager = mock(CacheManager.class);
    private final AdmissionConfigValidator admissionConfigValidator = mock(AdmissionConfigValidator.class);
    private final PlanEntitlementService planEntitlementService = mock(PlanEntitlementService.class);

    private OrganizationService service;

    @BeforeEach
    void setUp() {
        TenantContext.setOrganizationId(organizationId);
        when(organizationRepository.findByIdWithLock(organizationId)).thenReturn(Optional.of(organization()));
        service = new OrganizationService(
                branchRepository,
                organizationRepository,
                organizationQueryService,
                cacheManager,
                new AdmissionNumberFormat(),
                admissionConfigValidator,
                planEntitlementService
        );
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    private Organization organization() {
        return Organization.builder()
                .id(organizationId)
                .name("Greenfield School")
                .slug("greenfield")
                .build();
    }

    private Branch branch(String name, String code) {
        return Branch.builder()
                .id(branchId)
                .name(name)
                .code(code)
                .organization(organization())
                .isDefault(true)
                .build();
    }

    private void stubCreate() {
        when(branchRepository.existsByOrganizationIdAndIsDefault(organizationId, true)).thenReturn(true);
        when(organizationRepository.findById(organizationId)).thenReturn(Optional.of(organization()));
        when(branchRepository.save(any(Branch.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private void stubUpdate(Branch branch) {
        when(branchRepository.findByIdAndOrganizationId(branchId, organizationId)).thenReturn(Optional.of(branch));
        when(branchRepository.save(any(Branch.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private void organizationUsesBranchFormat(Organization organization) {
        AdmissionConfig config = new AdmissionConfig();
        config.setFormat("{PREFIX}{SEPARATOR}{BRANCH}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}");
        config.setEnabled(true);
        Map<String, Object> branding = new HashMap<>();
        branding.put("admissionConfig", objectMapper.convertValue(config, Map.class));
        organization.setBrandingConfig(branding);
    }

    @Test
    void jsonBindingDistinguishesOmittedCodeFromExplicitNull() throws Exception {
        ObjectMapper mapper = new ObjectMapper();

        BranchUpdateRequest omitted = mapper.readValue("{\"name\":\"Main Campus\"}", BranchUpdateRequest.class);
        assertFalse(omitted.isCodeProvided());
        assertNull(omitted.getCode());

        BranchUpdateRequest cleared = mapper.readValue("{\"code\":null}", BranchUpdateRequest.class);
        assertTrue(cleared.isCodeProvided());
        assertNull(cleared.getCode());

        BranchUpdateRequest changed = mapper.readValue("{\"code\":\"aba\"}", BranchUpdateRequest.class);
        assertTrue(changed.isCodeProvided());
        assertEquals("aba", changed.getCode());

        assertFalse(mapper.writeValueAsString(cleared).contains("codeProvided"));
    }

    @Test
    void createNormalizesTheBranchCode() {
        stubCreate();

        BranchResponse response = service.createBranch(
                new BranchCreateRequest("Main Campus", null, null, "  main  "));

        assertEquals("MAIN", response.code());
    }

    @Test
    void createRejectsADuplicateCodeInTheSameSchool() {
        when(branchRepository.existsByOrganizationIdAndCode(organizationId, "MAIN")).thenReturn(true);

        ConflictException error = assertThrows(ConflictException.class,
                () -> service.createBranch(new BranchCreateRequest("Main Campus", null, null, "MAIN")));

        assertTrue(error.getMessage().contains("MAIN"));
        verify(branchRepository, never()).save(any());
    }

    @Test
    void createRejectsInvalidCodeCharacters() {
        assertThrows(IllegalArgumentException.class,
                () -> service.createBranch(new BranchCreateRequest("Main Campus", null, null, "MAIN_")));
        verify(branchRepository, never()).save(any());
    }

    @Test
    void createAllowsAnEmptyCode() {
        // The organisation row lock is required before the branch limit is read.
        stubCreate();

        BranchResponse response = service.createBranch(
                new BranchCreateRequest("Main Campus", null, null, "   "));

        assertNull(response.code());
        verify(organizationRepository).findByIdWithLock(organizationId);
    }

    @Test
    void updateLeavesTheCodeAloneWhenTheFieldIsOmitted() {
        Branch branch = branch("Main Campus", "MAIN");
        stubUpdate(branch);

        BranchUpdateRequest request = new BranchUpdateRequest();
        request.setName("Main Campus Renamed");

        BranchResponse response = service.updateBranch(branchId, request);

        assertEquals("MAIN", response.code());
        verify(organizationRepository, never()).findById(any());
    }

    @Test
    void updateClearsTheCodeWhenExplicitlySentAsNullAndTheFormatDoesNotUseBranch() {
        Branch branch = branch("Main Campus", "MAIN");
        stubUpdate(branch);
        when(organizationRepository.findById(organizationId)).thenReturn(Optional.of(organization()));

        BranchUpdateRequest request = new BranchUpdateRequest();
        request.setCode(null);

        BranchResponse response = service.updateBranch(branchId, request);

        assertNull(response.code());
    }

    @Test
    void updateRejectsClearingTheCodeWhenTheEnabledFormatUsesBranch() {
        Branch branch = branch("Main Campus", "MAIN");
        stubUpdate(branch);
        Organization organization = organization();
        organizationUsesBranchFormat(organization);
        when(organizationRepository.findById(organizationId)).thenReturn(Optional.of(organization));

        BranchUpdateRequest request = new BranchUpdateRequest();
        request.setCode(null);

        ConflictException error = assertThrows(ConflictException.class,
                () -> service.updateBranch(branchId, request));

        assertTrue(error.getMessage().contains("{BRANCH}"));
        assertEquals("MAIN", branch.getCode());
        verify(branchRepository, never()).save(any());
    }

    @Test
    void updateRejectsADuplicateCodeOwnedByAnotherCampus() {
        Branch branch = branch("Main Campus", "MAIN");
        stubUpdate(branch);
        when(branchRepository.existsByOrganizationIdAndCodeAndIdNot(organizationId, "ABA", branchId))
                .thenReturn(true);

        BranchUpdateRequest request = new BranchUpdateRequest();
        request.setCode("ABA");

        assertThrows(ConflictException.class, () -> service.updateBranch(branchId, request));
        verify(branchRepository, never()).save(any());
    }

    @Test
    void savingAdmissionSettingsRunsTheAdmissionValidator() {
        Organization organization = organization();
        when(organizationRepository.findById(organizationId)).thenReturn(Optional.of(organization));
        when(organizationRepository.save(any(Organization.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdmissionConfig admissionConfig = new AdmissionConfig();
        admissionConfig.setFormat("{PREFIX}{SEPARATOR}{BRANCH}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}");
        BrandingConfig branding = new BrandingConfig(
                null, null, null, null, null, null, null, null, admissionConfig);

        service.updateOrganization(new OrganizationUpdateRequest(
                "Greenfield School", null, null, null, branding));

        verify(admissionConfigValidator).validate(any(AdmissionConfig.class), eq(organizationId));
    }

    @Test
    void savingUnrelatedBrandingDoesNotRunTheAdmissionValidator() {
        Organization organization = organization();
        when(organizationRepository.findById(organizationId)).thenReturn(Optional.of(organization));
        when(organizationRepository.save(any(Organization.class))).thenAnswer(invocation -> invocation.getArgument(0));

        BrandingConfig branding = new BrandingConfig(
                null, null, null, null, null, null, null, null, null);

        service.updateOrganization(new OrganizationUpdateRequest(
                "Greenfield School", null, null, null, branding));

        verifyNoInteractions(admissionConfigValidator);
    }
}
