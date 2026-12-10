package com.studywork.enums;

/**
 * Lifecycle of an assignment created by a teacher.
 */
public enum AssignmentStatus {
    /** Saved but not visible to students yet. */
    DRAFT,
    /** Visible to the classroom; students can submit. */
    PUBLISHED,
    /** No longer accepting submissions; kept for reference. */
    ARCHIVED
}
