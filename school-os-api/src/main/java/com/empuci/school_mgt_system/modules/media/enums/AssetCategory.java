package com.empuci.school_mgt_system.modules.media.enums;

public enum AssetCategory {
    /** School logo candidate: small PNG / JPEG / WEBP only. */
    LOGO,
    /** Letters, policies, circulars (pdf, docx, ...). */
    DOCUMENT,
    /** Spreadsheets used for bulk imports (xlsx, csv). */
    IMPORT_FILE,
    /** Any other picture. */
    IMAGE,
    /** Private image, audio, video or document referenced by an assessment question. */
    QUESTION_MEDIA,
    OTHER
}
