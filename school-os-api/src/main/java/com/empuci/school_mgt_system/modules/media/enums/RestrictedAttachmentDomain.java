package com.empuci.school_mgt_system.modules.media.enums;

/**
 * Isolated storage domains for sensitive files that must NEVER appear in the general
 * school media library (GET /assets) or be downloadable with ASSET_VIEW (ADR-05).
 */
public enum RestrictedAttachmentDomain {
    HOSTEL_WELFARE("HOSTEL_WELFARE_ATTACHMENT_VIEW", "HOSTEL_WELFARE_ATTACHMENT_MANAGE"),
    HOSTEL_DIETARY("HOSTEL_DIETARY_VIEW", "HOSTEL_DIETARY_MANAGE"),
    TRANSPORT_STAFF_CREDENTIAL("TRANSPORT_STAFF_DOC_VIEW", "TRANSPORT_STAFF_DOC_MANAGE"),
    TRANSPORT_VEHICLE_DOC("TRANSPORT_VEHICLE_VIEW", "TRANSPORT_VEHICLE_MANAGE"),
    TRANSPORT_INCIDENT("TRANSPORT_INCIDENT_VIEW", "TRANSPORT_INCIDENT_MANAGE"),
    TRANSPORT_PROVIDER_DOC("TRANSPORT_PROVIDER_VIEW", "TRANSPORT_PROVIDER_MANAGE");

    private final String defaultViewPermission;
    private final String defaultManagePermission;

    RestrictedAttachmentDomain(String defaultViewPermission, String defaultManagePermission) {
        this.defaultViewPermission = defaultViewPermission;
        this.defaultManagePermission = defaultManagePermission;
    }

    public String defaultViewPermission() {
        return defaultViewPermission;
    }

    public String defaultManagePermission() {
        return defaultManagePermission;
    }
}
