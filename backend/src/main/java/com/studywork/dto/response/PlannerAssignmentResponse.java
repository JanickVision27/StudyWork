package com.studywork.dto.response;

import com.studywork.entity.Assignment;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record PlannerAssignmentResponse(UUID id, String title, String instructions,
        String description, String classroomName, LocalDateTime dueDate, BigDecimal maxScore) {
    public static PlannerAssignmentResponse from(Assignment a) {
        return new PlannerAssignmentResponse(a.getId(), a.getTitle(), a.getInstructions(), a.getDescription(),
                a.getClassroom() == null ? "" : a.getClassroom().getClassName(), a.getDueDate(), a.getTotalMarks());
    }
}
