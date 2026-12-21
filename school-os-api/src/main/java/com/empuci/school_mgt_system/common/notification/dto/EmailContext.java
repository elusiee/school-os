package com.empuci.school_mgt_system.common.notification.dto;

import lombok.Getter;

@Getter
public enum EmailContext {
    ACCOUNT_CREATION("account-onboarding", "Welcome to Your School Portal!"),
    FEE_INVOICE_GENERATED("fee-invoice", "New School Fee Invoice Issued"),
    PAYMENT_RECEIPT("payment-receipt", "Official School Fee Payment Receipt"),
    REPORT_CARD_FINALIZED("report-card", "Term Academic Results Published"),
    ATTENDANCE_ALERT("attendance-alert", "Student Absence Notification"),
    STUDENT_GATE_MOVEMENT("student-gate-movement", "Student Gate Activity"),
    PAYMENT_FAILED("payment-failed", "Payment Processing Issue"),
    PASSWORD_RESET("password-reset", "Password Reset Request"),
    SCHOOL_DISCOVERY_CODE("school-discovery-code", "Your School OS sign-in code"),
    SCHOOL_REGISTRATION_CONFIRMED("school-registration-confirmation", "Confirm your email address"),
    STUDENT_PROMOTION("student-promotion", "Student Promotion Notification"),
    STUDENT_ADMISSION("student-admission", "New Student Admission Confirmation"),
    STUDENT_GRADUATION("student-graduation", "Student Graduation Announcement"),
    STUDENT_SUSPENSION("student-suspension", "Student Suspension Notice"),
    STUDENT_EXPULSION("student-expulsion", "Student Expulsion Notification"),
    PARENT_MEETING_INVITATION("parent-meeting-invitation", "Invitation to Parent-Teacher Meeting"),
    ASSIGNMENT_PUBLISHED("assignment-published", "New Assignment Published"),
    PARENT_STUDENT_LINKED("parent-student-linked", "New Student Connected to Your Profile"),
    PARENT_STUDENT_UNLINKED("parent-student-unlinked", "Student Disconnected from Your Profile"),
    SCHOOL_EVENT_ANNOUNCEMENT("school-event-announcement", "Upcoming School Event Notification"),
    SCHOOL_CLOSURE_ALERT("school-closure-alert", "School Closure Notification"),
    EMERGENCY_ALERT("emergency-alert", "Urgent School Emergency Alert"),
    CUSTOM_NOTIFICATION("custom-notification", "Custom Notification"),
    TENANT_EXPORT_REQUESTED("tenant-export-requested", "Your school data export is being prepared"),
    TENANT_EXPORT_READY("tenant-export-ready", "Your school data export is ready to download"),
    SCHOOL_DELETION_SCHEDULED("school-deletion-scheduled", "Your school has been scheduled for deletion"),
    SCHOOL_DATA_DELETED("school-data-deleted", "Your school data has been permanently deleted"),
    CAREER_CANDIDATE_EMAIL_VERIFICATION("career-candidate-email-verification", "Verify your Careers account"),
    CAREER_CANDIDATE_PASSWORD_RESET("career-candidate-password-reset", "Reset your Careers password"),
    CAREER_APPLICATION_SUBMITTED("career-application-submitted", "Your job application was submitted"),
    CAREER_APPLICATION_STATUS_UPDATED("career-application-status-updated", "Your job application status was updated"),
    CAREER_INTERVIEW_INVITATION("career-interview-invitation", "Interview invitation"),
    CAREER_INTERVIEW_RESCHEDULED("career-interview-rescheduled", "Your interview has been rescheduled"),
    CAREER_INTERVIEW_CANCELLED("career-interview-cancelled", "Your interview has been cancelled"),
    CAREER_INTERVIEW_REMINDER("career-interview-reminder", "Interview reminder"),
    CAREER_INTERVIEW_ASSIGNED("career-interview-assigned", "Interview assignment"),
    ASSESSMENT_SESSION_CHANGED("assessment-session-change", "Assessment Session Changed"),
    CAREER_OFFER_SENT("career-offer-sent", "Employment offer from your school"),
    CAREER_OFFER_REVOKED("career-offer-revoked", "Employment offer update"),
    CAREER_OFFER_ACCEPTED("career-offer-accepted", "Employment offer accepted"),
    CAREER_OFFER_DECLINED("career-offer-declined", "Employment offer declined");

    private final String templateName;
    private final String defaultSubject;

    EmailContext(String templateName, String defaultSubject) {
        this.templateName = templateName;
        this.defaultSubject = defaultSubject;
    }
}