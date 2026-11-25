package com.empuci.school_mgt_system.common.portal;

import lombok.Getter;

/**
 * Registry of frontend web portal pages and their respective route templates.
 * Matches TanStack Router definitions in school-os-frontend.
 */
@Getter
public enum PortalPageResource {

    /** School tenant root dashboard (/{slug}) */
    DASHBOARD("/"),

    /** School tenant login page (/{slug}/login) */
    LOGIN("/login"),

    /** Tenant password recovery setup (/{slug}/reset-password?token={token}) */
    RESET_PASSWORD("/reset-password?token=%s"),

    /** Student profile view in administrative and teacher contexts (/{slug}/students/{studentId}) */
    STUDENT_PROFILE("/students/%s"),

    /** Student roster table (/{slug}/students) */
    STUDENTS("/students"),

    /** Parent children schedule and profile portal (/{slug}/children) */
    CHILDREN("/children"),

    /** School attendance records view (/{slug}/attendance) */
    ATTENDANCE("/attendance"),

    /** Term academic scorecards and result cards (/{slug}/report-cards) */
    REPORT_CARDS("/report-cards"),

    /** Billing ledger, invoices and online payment checkout (/{slug}/finance/bills) */
    BILLS("/finance/bills"),

    /** Payment transaction receipts and history (/{slug}/finance/payments) */
    PAYMENTS("/finance/payments"),

    /** Fee structures management (/{slug}/finance/fees) */
    FEES("/finance/fees"),

    /** Academic events and sessions calendar (/{slug}/calendar) */
    CALENDAR("/calendar"),

    /** Notification and message alerts inbox (/{slug}/notifications) */
    NOTIFICATIONS("/notifications"),

    /** School public and broadcast announcements (/{slug}/communication/news) */
    NEWS("/communication/news"),

    /** Teacher and parent assignment screens (/{slug}/assignments) */
    ASSIGNMENTS("/assignments");

    private final String pathTemplate;

    PortalPageResource(String pathTemplate) {
        this.pathTemplate = pathTemplate;
    }
}
