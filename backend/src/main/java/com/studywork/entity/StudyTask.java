package com.studywork.entity;
import com.studywork.enums.ReminderType;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.studywork.enums.StudyTaskPriority;
import com.studywork.enums.StudyTaskStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * A student's study task, optionally linked to an assignment.
 * Maps to {@code V9__create_study_tasks.sql}.
 */
@Entity
@org.hibernate.annotations.DynamicUpdate
@Table(name = "study_tasks")
public class StudyTask {
    @Column(name = "reminder_email_sent")
    private boolean reminderEmailSent;
    @Column(name = "reminder_email_attempts")
    private int reminderEmailAttempts;
    @Column(name = "reminder_email_retry_at")
    private LocalDateTime reminderEmailRetryAt;
    @Column(name = "reminder_email_key")
    private UUID reminderEmailKey;

    private void resetReminders() {
        reminderSent = false;
        reminderEmailSent = false;
        reminderEmailAttempts = 0;
        reminderEmailRetryAt = null;
        reminderEmailKey = null;
    }

    @Column(name = "reminder_sent")
    private boolean reminderSent;
    public boolean isReminderSent() { return reminderSent; }

    @Enumerated(EnumType.STRING)
    @Column(name = "reminder_type", length = 20)
    private ReminderType reminderType = ReminderType.NONE;
    public ReminderType getReminderType() { return reminderType; }
    public void setReminderType(ReminderType value) {
        ReminderType next = value == null ? ReminderType.NONE : value;
        if (next != reminderType) resetReminders();
        reminderType = next;
    }


    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id")
    private User student;

    /** Optional link to the assignment this task belongs to (nullable column). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assignment_id")
    private Assignment assignment;

    @Column(name = "title", length = 255)
    private String title;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority", length = 20)
    private StudyTaskPriority priority;

    /**
     * Gemini-generated execution guide for this subtask — newline-separated
     * numbered steps (one per line), persisted when an AI study plan is
     * approved. Null for manually created tasks (the AI guide endpoint can
     * still generate one on demand).
     */
    @Column(name = "guide_steps", columnDefinition = "text")
    private String guideSteps;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20)
    private StudyTaskStatus status = StudyTaskStatus.TODO;

    @Column(name = "due_date")
    private LocalDateTime dueDate;

    @Column(name = "estimated_hours", precision = 5, scale = 2)
    private BigDecimal estimatedHours;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    // Manual implementations — relationship fields excluded by design.

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof StudyTask that)) {
            return false;
        }
        return id != null && id.equals(that.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "StudyTask{id=" + id + ", title='" + title + "', priority=" + priority
                + ", status=" + status + ", dueDate=" + dueDate + "}";
    }

    // Getters and setters

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public User getStudent() {
        return student;
    }

    public void setStudent(User student) {
        this.student = student;
    }

    public Assignment getAssignment() {
        return assignment;
    }

    public void setAssignment(Assignment assignment) {
        this.assignment = assignment;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public StudyTaskPriority getPriority() {
        return priority;
    }

    public void setPriority(StudyTaskPriority priority) {
        this.priority = priority;
    }

    public StudyTaskStatus getStatus() {
        return status;
    }

    public void setStatus(StudyTaskStatus status) {
        this.status = status;
    }

    public LocalDateTime getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDateTime dueDate) {
        if (!java.util.Objects.equals(this.dueDate == null ? null : this.dueDate.toLocalDate(),
                dueDate == null ? null : dueDate.toLocalDate())) resetReminders();
        this.dueDate = dueDate;
    }

    public BigDecimal getEstimatedHours() {
        return estimatedHours;
    }

    public void setEstimatedHours(BigDecimal estimatedHours) {
        this.estimatedHours = estimatedHours;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }
    public String getGuideSteps() { return guideSteps; }
    public void setGuideSteps(String guideSteps) { this.guideSteps = guideSteps; }
}
