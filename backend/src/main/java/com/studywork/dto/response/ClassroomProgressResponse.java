package com.studywork.dto.response;

import java.util.UUID;

/** Teacher dashboard entry: classroom name + submission stats. */
public class ClassroomProgressResponse {

    private UUID classroomId;
    private String className;
    private long enrolledStudents;
    private long totalSubmissions;
    private long gradedSubmissions;

    public ClassroomProgressResponse() {
    }

    public ClassroomProgressResponse(UUID classroomId, String className,
                                     long enrolledStudents, long totalSubmissions,
                                     long gradedSubmissions) {
        this.classroomId = classroomId;
        this.className = className;
        this.enrolledStudents = enrolledStudents;
        this.totalSubmissions = totalSubmissions;
        this.gradedSubmissions = gradedSubmissions;
    }

    public UUID getClassroomId() {
        return classroomId;
    }

    public void setClassroomId(UUID classroomId) {
        this.classroomId = classroomId;
    }

    public String getClassName() {
        return className;
    }

    public void setClassName(String className) {
        this.className = className;
    }

    public long getEnrolledStudents() {
        return enrolledStudents;
    }

    public void setEnrolledStudents(long enrolledStudents) {
        this.enrolledStudents = enrolledStudents;
    }

    public long getTotalSubmissions() {
        return totalSubmissions;
    }

    public void setTotalSubmissions(long totalSubmissions) {
        this.totalSubmissions = totalSubmissions;
    }

    public long getGradedSubmissions() {
        return gradedSubmissions;
    }

    public void setGradedSubmissions(long gradedSubmissions) {
        this.gradedSubmissions = gradedSubmissions;
    }
}
