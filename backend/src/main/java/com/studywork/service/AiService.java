package com.studywork.service;

import com.studywork.ai.AiPromptService;
import com.studywork.ai.AiResponseParser;
import com.studywork.ai.AiResponseValidator;
import com.studywork.ai.GeminiClient;
import com.studywork.dto.ai.AiPlanPayload;
import com.studywork.dto.ai.AiPlanItemDto;
import com.studywork.dto.ai.AssignmentBreakdownResponse;
import com.studywork.dto.ai.AssignmentExplanationResponse;
import com.studywork.dto.ai.BreakdownTaskSuggestion;
import com.studywork.dto.request.GenerateStudyPlanRequest;
import com.studywork.dto.request.ReviseStudyPlanRequest;
import com.studywork.dto.request.SaveBreakdownTasksRequest;
import com.studywork.dto.response.StudyPlanResponse;
import com.studywork.dto.response.StudyTaskResponse;
import com.studywork.dto.response.TaskGuideResponse;
import com.studywork.entity.Assignment;
import com.studywork.entity.Classroom;
import com.studywork.entity.StudyPlan;
import com.studywork.entity.StudyPlanItem;
import com.studywork.entity.StudyTask;
import com.studywork.entity.User;
import com.studywork.enums.AssignmentStatus;
import com.studywork.enums.ClassMemberStatus;
import com.studywork.enums.Role;
import com.studywork.enums.StudyPlanStatus;
import com.studywork.enums.StudyTaskStatus;
import com.studywork.exception.AiServiceException;
import com.studywork.exception.BadRequestException;
import com.studywork.exception.BusinessRuleException;
import com.studywork.exception.ForbiddenException;
import com.studywork.exception.ResourceNotFoundException;
import org.springframework.http.HttpStatus;
import com.studywork.repository.AssignmentRepository;
import com.studywork.repository.ClassMemberRepository;
import com.studywork.repository.StudyPlanItemRepository;
import com.studywork.repository.StudyPlanRepository;
import com.studywork.repository.StudyTaskRepository;
import com.studywork.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * AI features (STEPs 17–19): assignment explanation, assignment breakdown
 * with selective task saving, and the study-plan generate/approve/revise
 * workflow.
 *
 * <p>Every feature: JWT user → STUDENT role → enrolled in the assignment's
 * classroom → assignment PUBLISHED (drafts 404, archived 422) → prompt built
 * from database data only → {@link GeminiClient} → {@link AiResponseParser}
 * → {@link AiResponseValidator} (database truth) → structured response.
 * Nothing is persisted unless the student explicitly acts (breakdown tasks
 * are only saved when selected; plans start as DRAFT).</p>
 */
@Service
public class AiService {

    private static final int MAX_DEADLINES_IN_PROMPT = 10;

    private final GeminiClient geminiClient;
    private final AiPromptService promptService;
    private final AiResponseParser parser;
    private final AiResponseValidator validator;
    private final UserRepository userRepository;
    private final AssignmentRepository assignmentRepository;
    private final ClassMemberRepository classMemberRepository;
    private final StudyTaskRepository studyTaskRepository;
    private final StudyPlanRepository studyPlanRepository;
    private final StudyPlanItemRepository studyPlanItemRepository;

    public AiService(GeminiClient geminiClient,
                     AiPromptService promptService,
                     AiResponseParser parser,
                     AiResponseValidator validator,
                     UserRepository userRepository,
                     AssignmentRepository assignmentRepository,
                     ClassMemberRepository classMemberRepository,
                     StudyTaskRepository studyTaskRepository,
                     StudyPlanRepository studyPlanRepository,
                     StudyPlanItemRepository studyPlanItemRepository) {
        this.geminiClient = geminiClient;
        this.promptService = promptService;
        this.parser = parser;
        this.validator = validator;
        this.userRepository = userRepository;
        this.assignmentRepository = assignmentRepository;
        this.classMemberRepository = classMemberRepository;
        this.studyTaskRepository = studyTaskRepository;
        this.studyPlanRepository = studyPlanRepository;
        this.studyPlanItemRepository = studyPlanItemRepository;
    }

    // ------------------------------------------------------------------
    // STEP 17 — explanation
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public AssignmentExplanationResponse explainAssignment(String email,
                                                           UUID assignmentId) {
        Assignment assignment = requirePublishedForStudent(email, assignmentId);
        String userPrompt = promptService.explainAssignmentPrompt(assignment);

        String raw = geminiClient.generateContent(
                promptService.systemPrompt(), userPrompt, true);
        AssignmentExplanationResponse explanation =
                parser.parse(raw, AssignmentExplanationResponse.class);
        validator.validateExplanation(
                explanation.getSimpleExplanation(), explanation.getMainObjective());
        return explanation;
    }

    // ------------------------------------------------------------------
    // STEP 18 — breakdown + selective save
    // ------------------------------------------------------------------

    /** Returns structured suggestions; persists NOTHING (no auto-save). */
    @Transactional(readOnly = true)
    public AssignmentBreakdownResponse breakdownAssignment(String email,
                                                           UUID assignmentId) {
        Assignment assignment = requirePublishedForStudent(email, assignmentId);
        String userPrompt = promptService.breakdownAssignmentPrompt(assignment);

        String raw = geminiClient.generateContent(
                promptService.systemPrompt(), userPrompt, true);
        AssignmentBreakdownResponse breakdown =
                parser.parse(raw, AssignmentBreakdownResponse.class);
        validator.validateBreakdownSuggestions(breakdown.getSuggestions());
        return breakdown;
    }

    /**
     * Saves ONLY the student's selected suggestions as study tasks linked to
     * the assignment. Existing (assignment, student, title) tasks are
     * skipped — duplicates are never created.
     */
    @Transactional
    public List<StudyTaskResponse> saveBreakdownTasks(String email, UUID assignmentId,
                                                      SaveBreakdownTasksRequest request) {
        User student = requireStudent(email);
        Assignment assignment = requirePublishedForStudent(email, assignmentId);
        validator.validateBreakdownSuggestions(request.getSuggestions());

        Set<String> existingTitles = studyTaskRepository
                .findByStudentIdAndAssignmentId(student.getId(), assignmentId).stream()
                .map(t -> t.getTitle().trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());

        List<StudyTaskResponse> created = new ArrayList<>();
        for (BreakdownTaskSuggestion suggestion : request.getSuggestions()) {
            String title = suggestion.getTitle().trim();
            if (!existingTitles.add(title.toLowerCase(Locale.ROOT))) {
                continue; // duplicate — skip, never overwrite
            }
            StudyTask task = new StudyTask();
            task.setStudent(student);
            task.setAssignment(assignment);
            task.setTitle(title);
            task.setDescription(suggestion.getDescription());
            task.setPriority(suggestion.getSuggestedPriority());
            task.setStatus(StudyTaskStatus.TODO);
            task.setEstimatedHours(suggestion.getEstimatedHours());
            created.add(StudyTaskResponse.from(studyTaskRepository.save(task)));
        }
        return created;
    }

    // ------------------------------------------------------------------
    // STEP 19 — study plans
    // ------------------------------------------------------------------

    /** Generates and persists a new plan as DRAFT (validated against DB). */
    @Transactional
    public StudyPlanResponse generateStudyPlan(String email,
                                               GenerateStudyPlanRequest request) {
        User student = requireStudent(email);
        validateWindow(request.getStartDate(), request.getEndDate(),
                request.getAvailableHoursPerDay());

        List<StudyTask> pendingTasks = pendingTasks(student.getId());
        if (pendingTasks.isEmpty()) {
            throw new BusinessRuleException(
                    "No pending study tasks (TODO/IN_PROGRESS) to schedule");
        }
        List<String> deadlines = upcomingDeadlines(student);

        String userPrompt = promptService.generateStudyPlanPrompt(
                pendingTasks, deadlines, request.getStartDate(), request.getEndDate(),
                request.getAvailableHoursPerDay());
        String raw = geminiClient.generateContent(
                promptService.systemPrompt(), userPrompt, true);
        AiPlanPayload payload = parser.parse(raw, AiPlanPayload.class);

        return persistPlan(student, request.getStartDate(), request.getEndDate(),
                request.getAvailableHoursPerDay(), payload.getItems(),
                pendingTasks);
    }

    /** Owner + DRAFT → APPROVED. */
    @Transactional
    public StudyPlanResponse approveStudyPlan(String email, UUID planId) {
        User student = requireStudent(email);
        StudyPlan plan = requireOwnPlan(student, planId);
        if (plan.getStatus() != StudyPlanStatus.DRAFT) {
            throw new BusinessRuleException(
                    "Only DRAFT plans can be approved (current: "
                            + plan.getStatus() + ")");
        }
        plan.setStatus(StudyPlanStatus.APPROVED);
        studyPlanRepository.save(plan);
        return toPlanResponse(plan);
    }

    /**
     * Owner + DRAFT → new revised DRAFT version. The previous draft is kept
     * as ARCHIVED history with its original items (spec: revision keeps
     * history).
     */
    @Transactional
    public StudyPlanResponse reviseStudyPlan(String email, UUID planId,
                                             ReviseStudyPlanRequest request) {
        User student = requireStudent(email);
        StudyPlan plan = requireOwnPlan(student, planId);
        if (plan.getStatus() != StudyPlanStatus.DRAFT) {
            throw new BusinessRuleException(
                    "Only DRAFT plans can be revised (current: "
                            + plan.getStatus() + ")");
        }

        List<StudyTask> pendingTasks = pendingTasks(student.getId());
        if (pendingTasks.isEmpty()) {
            throw new BusinessRuleException(
                    "No pending study tasks (TODO/IN_PROGRESS) to schedule");
        }
        List<String> originalLines = plan.getItems().stream()
                .map(item -> (item.getStudyTask() != null
                        ? item.getStudyTask().getTitle() : "(removed task)")
                        + " on " + item.getScheduledDate()
                        + " (" + item.getAllocatedHours() + "h)")
                .toList();

        String userPrompt = promptService.reviseStudyPlanPrompt(
                originalLines, request.getFeedback(), pendingTasks,
                plan.getStartDate(), plan.getEndDate(),
                plan.getAvailableHoursPerDay());
        String raw = geminiClient.generateContent(
                promptService.systemPrompt(), userPrompt, true);
        AiPlanPayload payload = parser.parse(raw, AiPlanPayload.class);

        StudyPlanResponse revised = persistPlan(student, plan.getStartDate(),
                plan.getEndDate(), plan.getAvailableHoursPerDay(),
                payload.getItems(), pendingTasks);

        // Keep history: previous draft becomes ARCHIVED, still readable.
        plan.setStatus(StudyPlanStatus.ARCHIVED);
        studyPlanRepository.save(plan);
        return revised;
    }

    /** GET /api/v1/ai/study-plans/{id} — owner only (others → 404). */
    @Transactional(readOnly = true)
    public StudyPlanResponse getStudyPlan(String email, UUID planId) {
        User student = requireStudent(email);
        StudyPlan plan = requireOwnPlan(student, planId);
        return toPlanResponse(plan);
    }

    /** GET /api/v1/ai/study-plans — own plans, newest first. */
    @Transactional(readOnly = true)
    public List<StudyPlanResponse> listStudyPlans(String email) {
        User student = requireStudent(email);
        return studyPlanRepository.findByStudentId(student.getId()).stream()
                .sorted((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()))
                .map(this::toPlanResponse)
                .toList();
    }

    // ------------------------------------------------------------------
    // "How to do this task" — planner subtask guide (Gemini)
    // ------------------------------------------------------------------

    /**
     * POST /api/v1/ai/study-tasks/{taskId}/guide — owning student only
     * (foreign tasks → 404). Returns a numbered step-by-step guide generated
     * by Gemini for exactly that subtask; plain text, never JSON.
     */
    @Transactional(readOnly = true)
    public TaskGuideResponse taskGuide(String email, UUID taskId) {
        User student = requireStudent(email);
        StudyTask task = studyTaskRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Study task not found: " + taskId));
        if (task.getStudent() == null
                || !student.getId().equals(task.getStudent().getId())) {
            // Other students' tasks are not discoverable.
            throw new ResourceNotFoundException("Study task not found: " + taskId);
        }

        String raw = geminiClient.generateContent(
                promptService.systemPrompt(),
                promptService.taskGuidePrompt(task),
                false);
        if (raw == null || raw.isBlank()) {
            throw new AiServiceException(
                    "The AI returned an empty guide. Please try again.",
                    HttpStatus.BAD_GATEWAY);
        }
        String guide = raw.strip();
        if (guide.length() > 4000) {
            guide = guide.substring(0, 4000) + "…";
        }
        return new TaskGuideResponse(taskId, guide);
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /** STUDENT role + enrolled + PUBLISHED (draft → 404, archived → 422). */
    private Assignment requirePublishedForStudent(String email, UUID assignmentId) {
        User user = requireStudent(email);
        Assignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Assignment not found: " + assignmentId));
        Classroom classroom = assignment.getClassroom();
        if (classroom == null || !classMemberRepository.existsByClassroomAndStudent(
                classroom, user)) {
            throw new ForbiddenException(
                    "You are not enrolled in the classroom for this assignment");
        }
        if (assignment.getStatus() == AssignmentStatus.DRAFT) {
            throw new ResourceNotFoundException(
                    "Assignment not found: " + assignmentId);
        }
        if (assignment.getStatus() == AssignmentStatus.ARCHIVED) {
            throw new BusinessRuleException(
                    "This assignment is archived and AI features are unavailable");
        }
        return assignment;
    }

    private User requireStudent(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User not found: email=" + email));
        if (user.getRole() != Role.STUDENT) {
            throw new ForbiddenException("AI study features require a student account");
        }
        return user;
    }

    private StudyPlan requireOwnPlan(User student, UUID planId) {
        StudyPlan plan = studyPlanRepository.findById(planId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Study plan not found: " + planId));
        if (plan.getStudent() == null
                || !student.getId().equals(plan.getStudent().getId())) {
            // Other students' plans are not discoverable.
            throw new ResourceNotFoundException("Study plan not found: " + planId);
        }
        return plan;
    }

    private void validateWindow(LocalDate startDate, LocalDate endDate,
                                BigDecimal hoursPerDay) {
        if (startDate == null || endDate == null) {
            throw new BadRequestException("startDate and endDate are required");
        }
        if (!startDate.isBefore(endDate)) {
            throw new BadRequestException("startDate must be before endDate");
        }
        if (hoursPerDay == null || hoursPerDay.signum() <= 0) {
            throw new BadRequestException("availableHoursPerDay must be greater than 0");
        }
    }

    private List<StudyTask> pendingTasks(UUID studentId) {
        return studyTaskRepository.findByStudentIdAndStatusIn(studentId,
                List.of(StudyTaskStatus.TODO, StudyTaskStatus.IN_PROGRESS));
    }

    private List<String> upcomingDeadlines(User student) {
        Set<UUID> classroomIds = classMemberRepository.findByStudentId(student.getId())
                .stream()
                .filter(m -> m.getStatus() == ClassMemberStatus.ACTIVE)
                .map(m -> m.getClassroom().getId())
                .collect(Collectors.toSet());
        if (classroomIds.isEmpty()) {
            return List.of();
        }
        LocalDateTime now = LocalDateTime.now();
        return assignmentRepository.findByClassroomIdInAndStatus(
                        new ArrayList<>(classroomIds), AssignmentStatus.PUBLISHED).stream()
                .filter(a -> a.getDueDate() != null && a.getDueDate().isAfter(now))
                .sorted((a, b) -> a.getDueDate().compareTo(b.getDueDate()))
                .limit(MAX_DEADLINES_IN_PROMPT)
                .map(a -> AiPromptService.deadlineLine(
                        a.getId(), a.getTitle(), a.getDueDate()))
                .toList();
    }

    /**
     * Validates AI items against the DB truth and persists plan + items
     * (DRAFT). Throws {@link BusinessRuleException} before any write when
     * validation fails.
     */
    private StudyPlanResponse persistPlan(User student, LocalDate startDate,
                                          LocalDate endDate, BigDecimal hoursPerDay,
                                          List<AiPlanItemDto> items,
                                          List<StudyTask> pendingTasks) {
        Set<UUID> allowedIds = pendingTasks.stream()
                .map(StudyTask::getId)
                .collect(Collectors.toCollection(HashSet::new));
        validator.validatePlanItems(items, allowedIds, startDate, endDate, hoursPerDay);

        Map<UUID, StudyTask> taskById = pendingTasks.stream()
                .collect(Collectors.toMap(StudyTask::getId, t -> t, (a, b) -> a,
                        LinkedHashMap::new));

        StudyPlan plan = new StudyPlan();
        plan.setStudent(student);
        plan.setStartDate(startDate);
        plan.setEndDate(endDate);
        plan.setAvailableHoursPerDay(hoursPerDay);
        plan.setStatus(StudyPlanStatus.DRAFT);
        plan = studyPlanRepository.save(plan);

        List<StudyPlanItem> persistedItems = new ArrayList<>();
        for (AiPlanItemDto dto : items) {
            StudyPlanItem item = new StudyPlanItem();
            item.setStudyPlan(plan);
            item.setStudyTask(taskById.get(dto.getTaskId()));
            item.setScheduledDate(dto.getScheduledDate());
            item.setAllocatedHours(dto.getAllocatedHours());
            item.setAiReason(dto.getAiReason());
            persistedItems.add(studyPlanItemRepository.save(item));
        }
        plan.setItems(persistedItems);
        return toPlanResponse(plan);
    }

    private StudyPlanResponse toPlanResponse(StudyPlan plan) {
        List<StudyPlanItem> items = studyPlanItemRepository
                .findByStudyPlanId(plan.getId());
        return StudyPlanResponse.from(plan, items);
    }
}
