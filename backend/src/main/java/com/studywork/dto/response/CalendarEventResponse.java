package com.studywork.dto.response;

import java.time.LocalDate;
import java.util.UUID;

public record CalendarEventResponse(String type, UUID id, String title, String classroomName,
        String assignmentTitle, LocalDate date, Integer maxScore, Integer durationMinutes,
        String priority, boolean isCompleted) {}
