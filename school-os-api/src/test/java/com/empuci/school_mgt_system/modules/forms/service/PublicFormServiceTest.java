package com.empuci.school_mgt_system.modules.forms.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.forms.dto.request.SubmissionRequest;
import com.empuci.school_mgt_system.modules.forms.dto.response.PublicFormResponse;
import com.empuci.school_mgt_system.modules.forms.entity.CustomForm;
import com.empuci.school_mgt_system.modules.forms.entity.CustomFormField;
import com.empuci.school_mgt_system.modules.forms.entity.CustomFormSubmission;
import com.empuci.school_mgt_system.modules.forms.enums.FieldType;
import com.empuci.school_mgt_system.modules.forms.enums.FormAccessMode;
import com.empuci.school_mgt_system.modules.forms.enums.FormAudienceMode;
import com.empuci.school_mgt_system.modules.forms.enums.FormPurpose;
import com.empuci.school_mgt_system.modules.forms.enums.FormStatus;
import com.empuci.school_mgt_system.modules.forms.repository.CustomFormFieldRepository;
import com.empuci.school_mgt_system.modules.forms.repository.CustomFormRepository;
import com.empuci.school_mgt_system.modules.forms.repository.CustomFormSubmissionRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PublicFormServiceTest {

    private final OrganizationRepository organizationRepository = mock(OrganizationRepository.class);
    private final BranchRepository branchRepository = mock(BranchRepository.class);
    private final CustomFormRepository formRepository = mock(CustomFormRepository.class);
    private final CustomFormFieldRepository fieldRepository = mock(CustomFormFieldRepository.class);
    private final CustomFormSubmissionRepository submissionRepository = mock(CustomFormSubmissionRepository.class);

    private final PublicFormService service = new PublicFormService(
            organizationRepository, branchRepository,
            formRepository, fieldRepository, submissionRepository);

    private Organization organization;
    private Branch branch;
    private CustomForm form;
    private CustomFormField field;

    @BeforeEach
    void setUp() {
        organization = Organization.builder().id(UUID.randomUUID()).name("School").slug("school").build();
        branch = Branch.builder().id(UUID.randomUUID()).name("Main").organization(organization).isDefault(true).build();

        form = new CustomForm();
        form.setId(UUID.randomUUID());
        form.setOrganizationId(organization.getId());
        form.setPurpose(FormPurpose.STANDALONE);
        form.setSlug("admission-form");
        form.setTitle("Admission form");
        form.setDescription("Apply here");
        form.setStatus(FormStatus.PUBLISHED);
        form.setAccessMode(FormAccessMode.PUBLIC);
        form.setAudienceMode(FormAudienceMode.ALL);
        form.setSchemaVersion(3);
        form.setAllowMultipleSubmissions(true);
        form.setOpensAt(Instant.parse("2020-01-01T00:00:00Z"));
        form.setClosesAt(Instant.parse("2099-01-01T00:00:00Z"));

        field = new CustomFormField();
        field.setId(UUID.randomUUID());
        field.setOrganizationId(organization.getId());
        field.setFormId(form.getId());
        field.setFieldKey("full_name");
        field.setLabel("Full name");
        field.setHelpText("As on certificate");
        field.setFieldType(FieldType.TEXT);
        field.setRequired(true);
        field.setActive(true);
        field.setSensitive(false);
        field.setSortOrder(1);

        when(organizationRepository.findBySlug("school")).thenReturn(Optional.of(organization));
        when(branchRepository.findByIdAndOrganizationId(branch.getId(), organization.getId())).thenReturn(Optional.of(branch));
        when(formRepository.findByIdAndOrganizationId(form.getId(), organization.getId())).thenReturn(Optional.of(form));
        when(fieldRepository.findByOrganizationIdAndFormIdOrderBySortOrderAscIdAsc(organization.getId(), form.getId()))
                .thenReturn(List.of(field));
        when(submissionRepository.save(any(CustomFormSubmission.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void privateFormsAreUnavailableOnPublicEndpoints() {
        form.setAccessMode(FormAccessMode.PRIVATE);

        assertThatThrownBy(() -> service.getForm("school", branch.getId(), form.getId()))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Form not found");
        assertThatThrownBy(() -> service.submit("school", branch.getId(), form.getId(),
                new SubmissionRequest(Map.of("full_name", "Jane Doe"))))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Form not found");
    }

    @Test
    void publicFormWithSelectedAudienceRemainsPubliclyAccessibleAndSubmittable() {
        form.setAccessMode(FormAccessMode.PUBLIC);
        form.setAudienceMode(FormAudienceMode.SELECTED);

        PublicFormResponse response = service.getForm("school", branch.getId(), form.getId());
        assertThat(response.title()).isEqualTo("Admission form");

        service.submit("school", branch.getId(), form.getId(), new SubmissionRequest(Map.of("full_name", "Jane Doe")));
        verify(submissionRepository).save(any(CustomFormSubmission.class));
    }

    @Test
    void enabledPublicFormReturnsOnlyPublicDefinition() {
        PublicFormResponse response = service.getForm("school", branch.getId(), form.getId());

        assertThat(response.id()).isEqualTo(form.getId());
        assertThat(response.title()).isEqualTo("Admission form");
        assertThat(response.allowMultipleSubmissions()).isTrue();
        assertThat(response.fields()).hasSize(1);
        assertThat(response.fields().get(0).fieldKey()).isEqualTo("full_name");
        assertThat(response.fields().get(0).label()).isEqualTo("Full name");
        assertThat(response.fields().get(0).required()).isTrue();
        // no admin/internal metadata on public DTO
        assertThat(response.toString()).doesNotContain("schemaVersion");
        assertThat(response.toString()).doesNotContain("sensitive");
        assertThat(response.toString()).doesNotContain("organizationId");
    }

    @Test
    void draftFormsAreNotPubliclyAccessible() {
        form.setStatus(FormStatus.DRAFT);
        assertThatThrownBy(() -> service.getForm("school", branch.getId(), form.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void archivedFormsAreNotPubliclyAccessible() {
        form.setStatus(FormStatus.ARCHIVED);
        assertThatThrownBy(() -> service.getForm("school", branch.getId(), form.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void notYetOpenFormsAreNotPubliclyAccessible() {
        form.setOpensAt(Instant.parse("2099-01-01T00:00:00Z"));
        assertThatThrownBy(() -> service.getForm("school", branch.getId(), form.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void closedFormsAreNotPubliclyAccessible() {
        form.setClosesAt(Instant.parse("2020-01-02T00:00:00Z"));
        assertThatThrownBy(() -> service.getForm("school", branch.getId(), form.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void builtInFormsAreNotPubliclyAccessible() {
        form.setPurpose(FormPurpose.USER_REGISTRATION);
        assertThatThrownBy(() -> service.getForm("school", branch.getId(), form.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void anonymousSubmissionIsAllowedWhenMultipleSubmissionsEnabled() {
        service.submit("school", branch.getId(), form.getId(), new SubmissionRequest(Map.of("full_name", "Jane Doe")));

        var captor = org.mockito.ArgumentCaptor.forClass(CustomFormSubmission.class);
        verify(submissionRepository).save(captor.capture());
        CustomFormSubmission saved = captor.getValue();
        assertThat(saved.getOrganizationId()).isEqualTo(organization.getId());
        assertThat(saved.getFormId()).isEqualTo(form.getId());
        assertThat(saved.getFormSchemaVersion()).isEqualTo(3);
        assertThat(saved.getBranchId()).isEqualTo(branch.getId());
        assertThat(saved.getSubmittedBy()).isNull();
        assertThat(saved.getAnswers()).containsEntry("full_name", "Jane Doe");
    }

    @Test
    void anonymousSubmissionIsRejectedWhenMultipleSubmissionsDisabled() {
        form.setAllowMultipleSubmissions(false);

        assertThatThrownBy(() -> service.submit("school", branch.getId(), form.getId(), new SubmissionRequest(Map.of("full_name", "Jane Doe"))))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));

        // but the form remains viewable
        PublicFormResponse response = service.getForm("school", branch.getId(), form.getId());
        assertThat(response.title()).isEqualTo("Admission form");
    }

    @Test
    void invalidBranchIsRejected() {
        UUID otherBranchId = UUID.randomUUID();
        when(branchRepository.findByIdAndOrganizationId(otherBranchId, organization.getId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getForm("school", otherBranchId, form.getId()))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Branch not found");
    }

    @Test
    void crossTenantFormIsNotAccessible() {
        Organization otherOrg = Organization.builder().id(UUID.randomUUID()).name("Other").slug("other").build();
        Branch otherBranch = Branch.builder().id(UUID.randomUUID()).name("Other").organization(otherOrg).isDefault(true).build();
        when(organizationRepository.findBySlug("other")).thenReturn(Optional.of(otherOrg));
        when(branchRepository.findByIdAndOrganizationId(otherBranch.getId(), otherOrg.getId())).thenReturn(Optional.of(otherBranch));
        when(formRepository.findByIdAndOrganizationId(form.getId(), otherOrg.getId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getForm("other", otherBranch.getId(), form.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void switchingFormToPrivateRevokesPublicAccessImmediately() {
        PublicFormResponse before = service.getForm("school", branch.getId(), form.getId());
        assertThat(before.title()).isEqualTo("Admission form");

        form.setAccessMode(FormAccessMode.PRIVATE);

        assertThatThrownBy(() -> service.getForm("school", branch.getId(), form.getId()))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Form not found");
    }
}