package com.studywork.dto.response;

import java.util.ArrayList;
import java.util.List;

/**
 * Teacher dashboard statistics — computed from the database with a fixed
 * number of aggregate queries (no N+1).
 *
 * <p>Definitions (documented): {@code pendingSubmissions} = submissions with
 * status SUBMITTED or LATE (new work awaiting review); {@code pendingGrading}
 * = submissions with no feedback record yet (work still needing marks).</p>
 */
public class TeacherDashboardResponse {

    private int totalClassrooms;
    private long totalEnrolledStudents;
    private int publishedAssignments;
    private int draftAssignments;
    private long totalSubmissions;
    private long pendingSubmissions;
    private long pendingGrading;
    private List<DashboardAssignmentInfo> recentAssignments = new ArrayList<>();
    private List<DashboardDeadlineResponse> upcomingDeadlines = new ArrayList<>();
    private List<ClassroomProgressResponse> classroomProgress = new ArrayList<>();

    public TeacherDashboardResponse() {
    }

    public int getTotalClassrooms() {
        return totalClassrooms;
    }

    public void setTotalClassrooms(int totalClassrooms) {
        this.totalClassrooms = totalClassrooms;
    }

    public long getTotalEnrolledStudents() {
        return totalEnrolledStudents;
    }

    public void setTotalEnrolledStudents(long totalEnrolledStudents) {
        this.totalEnrolledStudents = totalEnrolledStudents;
    }

    public int getPublishedAssignments() {
        return publishedAssignments;
    }

    public void setPublishedAssignments(int publishedAssignments) {
        this.publishedAssignments = publishedAssignments;
    }

    public int getDraftAssignments() {
        return draftAssignments;
    }

    public void setDraftAssignments(int draftAssignments) {
        this.draftAssignments = draftAssignments;
    }

    public long getTotalSubmissions() {
        return totalSubmissions;
    }

    public void setTotalSubmissions(long totalSubmissions) {
        this.totalSubmissions = totalSubmissions;
    }

    public long getPendingSubmissions() {
        return pendingSubmissions;
    }

    public void setPendingSubmissions(long pendingSubmissions) {
        this.pendingSubmissions = pendingSubmissions;
    }

    public long getPendingGrading() {
        return pendingGrading;
    }

    public void setPendingGrading(long pendingGrading) {
        this.pendingGrading = pendingGrading;
    }

    public List<DashboardAssignmentInfo> getRecentAssignments() {
        return recentAssignments;
    }

    public void setRecentAssignments(List<DashboardAssignmentInfo> recentAssignments) {
        this.recentAssignments = recentAssignments;
    }

    public List<DashboardDeadlineResponse> getUpcomingDeadlines() {
        return upcomingDeadlines;
    }

    public void setUpcomingDeadlines(List<DashboardDeadlineResponse> upcomingDeadlines) {
        this.upcomingDeadlines = upcomingDeadlines;
    }

    public List<ClassroomProgressResponse> getClassroomProgress() {
        return classroomProgress;
    }

    public void setClassroomProgress(List<ClassroomProgressResponse> classroomProgress) {
        this.classroomProgress = classroomProgress;
    }
}
