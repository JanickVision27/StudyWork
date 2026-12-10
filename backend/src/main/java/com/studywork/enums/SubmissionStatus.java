package com.studywork.enums;

/**
 * State of a student submission (one per assignment, multiple attempts).
 */
public enum SubmissionStatus {
    /** Submitted on or before the due date. */
    SUBMITTED,
    /** Submitted after the due date. */
    LATE,
    /** Teacher asked the student to submit again. */
    RESUBMISSION_REQUESTED,
    /** Teacher awarded marks; submission is final. */
    GRADED
}
