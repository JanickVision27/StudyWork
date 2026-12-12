package com.studywork.ai;

import com.studywork.entity.Assignment;
import com.studywork.entity.StudyTask;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Builds system and user prompts for the Gemini calls (STEP 16/17/18/19).
 *
 * <p><b>System prompt safety rules</b> (enforced for every feature):</p>
 * <ul>
 *   <li>identify as an academic assistant,</li>
 *   <li>answer only from the provided data — never invent assignment
 *       requirements,</li>
 *   <li>distinguish teacher-stated requirements from general
 *       suggestions,</li>
 *   <li>never approve, submit or grade anything,</li>
 *   <li>never share other students' data,</li>
 *   <li>no legal or professional advice.</li>
 * </ul>
 *
 * <p><b>Minimal necessary context:</b> user prompts carry only the domain
 * data required for the task (titles, descriptions, instructions, ids,
 * hours, dates) — never passwords, emails, tokens or other students'
 * information.</p>
 */
@Component
public class AiPromptService {

    static final String SYSTEM_PROMPT = """
            You are the academic assistant inside StudyWork, a study platform \
            for students and teachers. Follow these rules without exception:
            1. Identify yourself as an academic assistant.
            2. Answer only from the data explicitly provided in the user message. \
            Never invent, guess or assume assignment requirements, deadlines, \
            formats or grading criteria that are not stated.
            3. Clearly distinguish requirements stated by the teacher in the \
            provided material from your own general suggestions; label suggestions \
            as "general suggestion".
            4. Never approve, submit, publish or grade anything, and never claim \
            that any action was performed on the platform.
            5. Never request, reveal or reference data about other students.
            6. Give no legal, medical, financial or other professional advice.
            7. Respond with JSON only when the user message asks for JSON, using \
            exactly the requested schema.
            """;

    /** Returns the shared system prompt (same for every AI feature). */
    public String systemPrompt() {
        return SYSTEM_PROMPT;
    }

    /** STEP 17 — assignment explanation prompt. */
    public String explainAssignmentPrompt(Assignment assignment) {
        return """
                Explain the following assignment to the student.

                Rules: Only reference explicitly stated requirements. Mark general \
                suggestions clearly as "general suggestion". Do not invent any \
                requirement, deadline or deliverable.

                Assignment data (from the database):
                - Title: %s
                - Description: %s
                - Instructions: %s

                Respond with JSON only, using this exact schema:
                {
                  "simpleExplanation": "plain-language summary",
                  "mainObjective": "what the assignment asks for",
                  "importantRequirements": ["explicitly stated requirement", ...],
                  "expectedDeliverables": ["explicitly stated deliverable", ...],
                  "importantConstraints": ["explicitly stated constraint", ...],
                  "suggestedApproach": "steps to approach the work (label general \
                suggestions as such)",
                  "potentiallyConfusingParts": ["parts that may confuse, only if \
                derivable from the provided text", ...]
                }
                """.formatted(
                nz(assignment.getTitle()),
                nz(assignment.getDescription()),
                nz(assignment.getInstructions()));
    }

    /** STEP 18 — assignment breakdown prompt. */
    public String breakdownAssignmentPrompt(Assignment assignment) {
        return """
                Break the following assignment into concrete study tasks.

                Rules: Only use information explicitly present in the assignment \
                data. Suggested tasks are proposals — they are NOT saved and the \
                student chooses which to keep. Do not invent requirements.

                Assignment data (from the database):
                - Title: %s
                - Description: %s
                - Instructions: %s
                - Total marks: %s
                - Due date: %s

                Respond with JSON only, using this exact schema:
                {
                  "suggestions": [
                    {
                      "title": "short task title",
                      "description": "what to do",
                      "suggestedPriority": "LOW | MEDIUM | HIGH | URGENT",
                      "estimatedHours": 2.5,
                      "suggestedOrder": 1
                    }
                  ]
                }
                Use 1..n for suggestedOrder. estimatedHours must be > 0.
                """.formatted(
                nz(assignment.getTitle()),
                nz(assignment.getDescription()),
                nz(assignment.getInstructions()),
                assignment.getTotalMarks(),
                assignment.getDueDate());
    }

    /** STEP 19 — study plan generation prompt (real tasks, real deadlines). */
    public String generateStudyPlanPrompt(List<StudyTask> pendingTasks,
                                          List<String> upcomingDeadlines,
                                          LocalDate startDate, LocalDate endDate,
                                          BigDecimal availableHoursPerDay) {
        StringBuilder tasks = new StringBuilder();
        for (StudyTask task : pendingTasks) {
            tasks.append("- id=%s | title=%s | priority=%s | estimatedHours=%s%n"
                    .formatted(task.getId(), task.getTitle(),
                            task.getPriority(), task.getEstimatedHours()));
        }
        StringBuilder deadlines = new StringBuilder();
        for (String deadline : upcomingDeadlines) {
            deadlines.append("- ").append(deadline).append('\n');
        }
        return """
                Create a study plan that schedules the student's own pending tasks \
                across the requested date window.

                Rules: Schedule ONLY the task ids listed below. Never invent tasks. \
                Every scheduled date must be inside the window. Daily allocated \
                hours must never exceed the daily limit. Tasks may be split across \
                days but each task's total allocation must not exceed its estimated \
                hours.

                Window: %s to %s (inclusive), max %s hours per day.

                Pending tasks (from the database):
                %s
                Upcoming assignment deadlines (from the database):
                %s

                Respond with JSON only, using this exact schema:
                {
                  "items": [
                    {"taskId": "<uuid>", "scheduledDate": "yyyy-MM-dd", \
                "allocatedHours": 1.5, "aiReason": "why this slot"}
                  ]
                }
                """.formatted(startDate, endDate, availableHoursPerDay,
                tasks.isEmpty() ? "(none)" : tasks, deadlines.isEmpty()
                        ? "(none)" : deadlines);
    }

    /** STEP 19 — revision prompt: original plan + student feedback + real tasks. */
    public String reviseStudyPlanPrompt(List<String> originalPlanLines,
                                        String feedback,
                                        List<StudyTask> pendingTasks,
                                        LocalDate startDate, LocalDate endDate,
                                        BigDecimal availableHoursPerDay) {
        StringBuilder plan = new StringBuilder();
        for (String line : originalPlanLines) {
            plan.append("- ").append(line).append('\n');
        }
        StringBuilder tasks = new StringBuilder();
        for (StudyTask task : pendingTasks) {
            tasks.append("- id=%s | title=%s | priority=%s | estimatedHours=%s%n"
                    .formatted(task.getId(), task.getTitle(),
                            task.getPriority(), task.getEstimatedHours()));
        }
        return """
                Revise the study plan below according to the student's feedback.

                Rules: Schedule ONLY the task ids listed. Never invent tasks. Dates \
                must stay inside the window. Daily allocated hours must not exceed \
                the daily limit.

                Window: %s to %s, max %s hours per day.

                Original plan:
                %s
                Student feedback:
                %s
                Available tasks (from the database):
                %s

                Respond with JSON only, same schema as before:
                {"items":[{"taskId":"<uuid>","scheduledDate":"yyyy-MM-dd",\
                "allocatedHours":1.5,"aiReason":"..."}]}
                """.formatted(startDate, endDate, availableHoursPerDay,
                plan.isEmpty() ? "(empty)" : plan,
                feedback,
                tasks.isEmpty() ? "(none)" : tasks);
    }

    /**
     * STEP: "How to do this task" — a step-by-step guide for one exact study
     * subtask, shown in the planner's expandable task accordion. Plain-text
     * (non-JSON) numbered instructions.
     */
    public String taskGuidePrompt(StudyTask task) {
        String assignmentContext = task.getAssignment() != null
                ? "\n- Related assignment: " + task.getAssignment().getTitle()
                + (task.getAssignment().getInstructions() != null
                        ? "\n- Assignment instructions: " + task.getAssignment().getInstructions()
                        : "")
                : "\n- Related assignment: (general study task)";
        return """
                Give the student a step-by-step guide for completing exactly ONE study subtask.

                Rules: Base the guide only on the task data below. Keep it practical and
                beginner-friendly: 4 to 8 numbered steps, each one concrete action.
                Plain text only — no JSON, no markdown headings, no preamble.

                Task data (from the database):
                - Title: %s
                - Description: %s
                - Priority: %s
                - Estimated time: %s hours%s

                Respond with the numbered steps only, for example:
                1. First concrete action.
                2. Next concrete action.
                """.formatted(nz(task.getTitle()), nz(task.getDescription()),
                nz(task.getPriority() == null ? null : task.getPriority().name()),
                task.getEstimatedHours() == null ? "(not set)" : task.getEstimatedHours(),
                assignmentContext);
    }

    /** Compact, privacy-safe description of an assignment for deadline lists. */
    public static String deadlineLine(UUID assignmentId, String title,
                                      LocalDateTime dueDate) {
        return assignmentId + " | " + title + " | due " + dueDate;
    }

    private static String nz(String value) {
        return value == null ? "(not provided)" : value;
    }
}
