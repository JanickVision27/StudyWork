package com.studywork.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

/** Per-classroom grading workload summary (teacher view). */
public class GradingSummaryResponse {

    private UUID classroomId;
    private long totalSubmissions;
    private long graded;
    private long pending;
    private BigDecimal averageMarks;

    public GradingSummaryResponse() {
    }

    public GradingSummaryResponse(UUID classroomId, long totalSubmissions,
                                  long graded, long pending, BigDecimal averageMarks) {
        this.classroomId = classroomId;
        this.totalSubmissions = totalSubmissions;
        this.graded = graded;
        this.pending = pending;
        this.averageMarks = averageMarks;
    }

    public UUID getClassroomId() {
        return classroomId;
    }

    public void setClassroomId(UUID classroomId) {
        this.classroomId = classroomId;
    }

    public long getTotalSubmissions() {
        return totalSubmissions;
    }

    public void setTotalSubmissions(long totalSubmissions) {
        this.totalSubmissions = totalSubmissions;
    }

    public long getGraded() {
        return graded;
    }

    public void setGraded(long graded) {
        this.graded = graded;
    }

    public long getPending() {
        return pending;
    }

    public void setPending(long pending) {
        this.pending = pending;
    }

    public BigDecimal getAverageMarks() {
        return averageMarks;
    }

    public void setAverageMarks(BigDecimal averageMarks) {
        this.averageMarks = averageMarks;
    }
}
