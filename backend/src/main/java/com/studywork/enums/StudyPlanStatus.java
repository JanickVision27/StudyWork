package com.studywork.enums;

/**
 * State of an (AI-assisted) study plan. Plans start as DRAFT, are approved by the
 * student (or teacher, per business rules) and may be archived later.
 */
public enum StudyPlanStatus {
    DRAFT,
    APPROVED,
    ARCHIVED
}
