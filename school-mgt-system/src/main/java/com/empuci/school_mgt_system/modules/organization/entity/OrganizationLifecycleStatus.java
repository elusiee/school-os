package com.empuci.school_mgt_system.modules.organization.entity;

/**
 * Where a school is in its lifecycle.
 *
 * <p>{@code PENDING_DELETION} means the owner or a platform admin asked for the school to be
 * removed and the grace period is running. The school stays fully usable until the scheduled
 * moment so the request can be cancelled, and the purge worker only acts on the recorded
 * {@code deletionScheduledFor} timestamp.</p>
 */
public enum OrganizationLifecycleStatus {
    ACTIVE,
    PENDING_DELETION
}
