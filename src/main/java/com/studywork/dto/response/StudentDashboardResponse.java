package com.studywork.dto.response;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Student dashboard statistics — every value is computed from the database
 * (never by AI) with a fixed number of aggregate queries.
 *
 * <p>Definitions (documented): {@code availablePublishedAssignments} counts
 * published assignments of enrolled classrooms; {@code submittedAssignments}
 * those with a submission; {@code overdueAssignments} those with
 * {@code dueDate < now} and no submission; {@code pendingAssignments} those
 * with no submission and {@code dueDate >= now}. Pending tasks are
 * TODO + IN_PROGRESS.</p>
 */
public class StudentDashboardResponse {

    private int enrolledClassrooms;
    private int availablePublishedAssignments;
    private int submittedAssignments;
    private int pendingAssignments;
    private int overdueAssignments;
    private List<DashboardDeadlineResponse> upcomingDeadlines = new ArrayList<>();
    private List<DashboardGradeResponse> recentGrades = new ArrayList<>();
    private List<DashboardFeedbackResponse> recentFeedback = new ArrayList<>();
    private int totalStudyTasks;
    private int completedTasks;
    private int pendingTasks;
    private double taskCompletionPercentage;

    public StudentDashboardResponse() {
    }

    /** Recomputes {@link #taskCompletionPercentage} from the task counters. */
    public void recalculateTaskPercentage() {
        this.taskCompletionPercentage = totalStudyTasks == 0 ? 0.0
                : BigDecimal.valueOf(completedTasks * 100.0 / totalStudyTasks)
                        .setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    public int getEnrolledClassrooms() {
        return enrolledClassrooms;
    }

    public void setEnrolledClassrooms(int enrolledClassrooms) {
        this.enrolledClassrooms = enrolledClassrooms;
    }

    public int getAvailablePublishedAssignments() {
        return availablePublishedAssignments;
    }

    public void setAvailablePublishedAssignments(int availablePublishedAssignments) {
        this.availablePublishedAssignments = availablePublishedAssignments;
    }

    public int getSubmittedAssignments() {
        return submittedAssignments;
    }

    public void setSubmittedAssignments(int submittedAssignments) {
        this.submittedAssignments = submittedAssignments;
    }

    public int getPendingAssignments() {
        return pendingAssignments;
    }

    public void setPendingAssignments(int pendingAssignments) {
        this.pendingAssignments = pendingAssignments;
    }

    public int getOverdueAssignments() {
        return overdueAssignments;
    }

    public void setOverdueAssignments(int overdueAssignments) {
        this.overdueAssignments = overdueAssignments;
    }

    public List<DashboardDeadlineResponse> getUpcomingDeadlines() {
        return upcomingDeadlines;
    }

    public void setUpcomingDeadlines(List<DashboardDeadlineResponse> upcomingDeadlines) {
        this.upcomingDeadlines = upcomingDeadlines;
    }

    public List<DashboardGradeResponse> getRecentGrades() {
        return recentGrades;
    }

    public void setRecentGrades(List<DashboardGradeResponse> recentGrades) {
        this.recentGrades = recentGrades;
    }

    public List<DashboardFeedbackResponse> getRecentFeedback() {
        return recentFeedback;
    }

    public void setRecentFeedback(List<DashboardFeedbackResponse> recentFeedback) {
        this.recentFeedback = recentFeedback;
    }

    public int getTotalStudyTasks() {
        return totalStudyTasks;
    }

    public void setTotalStudyTasks(int totalStudyTasks) {
        this.totalStudyTasks = totalStudyTasks;
    }

    public int getCompletedTasks() {
        return completedTasks;
    }

    public void setCompletedTasks(int completedTasks) {
        this.completedTasks = completedTasks;
    }

    public int getPendingTasks() {
        return pendingTasks;
    }

    public void setPendingTasks(int pendingTasks) {
        this.pendingTasks = pendingTasks;
    }

    public double getTaskCompletionPercentage() {
        return taskCompletionPercentage;
    }

    public void setTaskCompletionPercentage(double taskCompletionPercentage) {
        this.taskCompletionPercentage = taskCompletionPercentage;
    }
}
