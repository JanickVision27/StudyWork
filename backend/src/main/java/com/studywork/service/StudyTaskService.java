package com.studywork.service;

import com.studywork.dto.request.CreateStudyTaskRequest;
import com.studywork.dto.request.UpdateStudyTaskRequest;
import com.studywork.dto.request.UpdateStudyTaskStatusRequest;
import com.studywork.dto.response.PageResponse;
import com.studywork.dto.response.StudyTaskResponse;
import com.studywork.entity.Assignment;
import com.studywork.entity.Classroom;
import com.studywork.entity.StudyTask;
import com.studywork.entity.User;
import com.studywork.enums.Role;
import com.studywork.enums.StudyTaskPriority;
import com.studywork.enums.StudyTaskStatus;
import com.studywork.exception.BadRequestException;
import com.studywork.exception.BusinessRuleException;
import com.studywork.exception.ForbiddenException;
import com.studywork.exception.ResourceNotFoundException;
import com.studywork.repository.AssignmentRepository;
import com.studywork.repository.ClassMemberRepository;
import com.studywork.repository.StudyTaskRepository;
import com.studywork.repository.UserRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Student personal task CRUD (STEP 14).
 *
 * <p>Ownership: every operation resolves the caller's own tasks only — other
 * students' tasks are never visible (404 on foreign ids, empty lists).</p>
 *
 * <p>Status transitions (documented):</p>
 * <ul>
 *   <li>TODO → IN_PROGRESS | COMPLETED | CANCELLED</li>
 *   <li>IN_PROGRESS → TODO | COMPLETED | CANCELLED</li>
 *   <li>COMPLETED → IN_PROGRESS (reopen)</li>
 *   <li>CANCELLED → TODO (restore)</li>
 *   <li>self-transition → 422</li>
 * </ul>
 *
 * <p>Completing a task NEVER touches assignment submission status — study
 * tasks are personal and independent (spec requirement; asserted by tests).</p>
 */
@Service
public class StudyTaskService {

    private static final Map<StudyTaskStatus, List<StudyTaskStatus>> ALLOWED_TRANSITIONS =
            Map.of(
                    StudyTaskStatus.TODO,
                    List.of(StudyTaskStatus.IN_PROGRESS, StudyTaskStatus.COMPLETED,
                            StudyTaskStatus.CANCELLED),
                    StudyTaskStatus.IN_PROGRESS,
                    List.of(StudyTaskStatus.TODO, StudyTaskStatus.COMPLETED,
                            StudyTaskStatus.CANCELLED),
                    StudyTaskStatus.COMPLETED,
                    List.of(StudyTaskStatus.IN_PROGRESS),
                    StudyTaskStatus.CANCELLED,
                    List.of(StudyTaskStatus.TODO));

    private static final List<String> SORTABLE_FIELDS =
            List.of("dueDate", "createdAt", "updatedAt", "title", "priority");

    private final StudyTaskRepository studyTaskRepository;
    private final AssignmentRepository assignmentRepository;
    private final ClassMemberRepository classMemberRepository;
    private final UserRepository userRepository;

    public StudyTaskService(StudyTaskRepository studyTaskRepository,
                            AssignmentRepository assignmentRepository,
                            ClassMemberRepository classMemberRepository,
                            UserRepository userRepository) {
        this.studyTaskRepository = studyTaskRepository;
        this.assignmentRepository = assignmentRepository;
        this.classMemberRepository = classMemberRepository;
        this.userRepository = userRepository;
    }

    // ------------------------------------------------------------------
    // Create / read
    // ------------------------------------------------------------------

    /** POST /api/v1/study-tasks — STUDENT only. */
    @Transactional
    public StudyTaskResponse createTask(String email, CreateStudyTaskRequest request) {
        User student = requireStudent(email);

        if (request.getEstimatedHours() == null
                || request.getEstimatedHours().signum() <= 0) {
            throw new BadRequestException("Estimated hours must be greater than 0");
        }

        StudyTask task = new StudyTask();
        task.setStudent(student);
        task.setTitle(request.getTitle().trim());
        task.setDescription(request.getDescription());
        task.setPriority(request.getPriority() != null
                ? request.getPriority() : StudyTaskPriority.MEDIUM);
        task.setStatus(StudyTaskStatus.TODO);
        task.setDueDate(request.getDueDate());
        task.setEstimatedHours(request.getEstimatedHours());

        if (request.getAssignmentId() != null) {
            Assignment assignment = assignmentRepository.findById(request.getAssignmentId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Assignment not found: " + request.getAssignmentId()));
            Classroom classroom = assignment.getClassroom();
            if (classroom == null || !classMemberRepository.existsByClassroomAndStudent(
                    classroom, student)) {
                throw new ForbiddenException(
                        "You are not enrolled in the classroom for this assignment");
            }
            task.setAssignment(assignment);
        }

        return StudyTaskResponse.from(studyTaskRepository.save(task));
    }

    /**
     * GET /api/v1/study-tasks — own tasks only, with optional filters
     * ({@code status}, {@code priority}, {@code dueFrom}, {@code dueTo}),
     * pagination ({@code page}, {@code size}) and sorting ({@code sort} =
     * {@code field,asc|desc}, whitelisted fields, default {@code createdAt,desc}).
     */
    @Transactional(readOnly = true)
    public PageResponse<StudyTaskResponse> getTasks(String email,
                                                    StudyTaskStatus status,
                                                    StudyTaskPriority priority,
                                                    LocalDateTime dueFrom,
                                                    LocalDateTime dueTo,
                                                    String sort,
                                                    Pageable pageable) {
        User student = requireStudent(email);

        Specification<StudyTask> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("student").get("id"), student.getId()));
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (priority != null) {
                predicates.add(cb.equal(root.get("priority"), priority));
            }
            if (dueFrom != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("dueDate"), dueFrom));
            }
            if (dueTo != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("dueDate"), dueTo));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<StudyTask> page = studyTaskRepository.findAll(spec,
                resolvePageable(sort, pageable));
        return PageResponse.from(page, StudyTaskResponse::from);
    }

    /** GET /api/v1/study-tasks/upcoming — future due, not done, dueDate asc. */
    @Transactional(readOnly = true)
    public PageResponse<StudyTaskResponse> getUpcomingTasks(String email, Pageable pageable) {
        User student = requireStudent(email);
        LocalDateTime now = LocalDateTime.now();

        Specification<StudyTask> spec = (root, query, cb) -> cb.and(
                cb.equal(root.get("student").get("id"), student.getId()),
                cb.isNotNull(root.get("dueDate")),
                cb.greaterThan(root.get("dueDate"), now),
                cb.not(root.get("status").in(
                        StudyTaskStatus.COMPLETED, StudyTaskStatus.CANCELLED)));

        Page<StudyTask> page = studyTaskRepository.findAll(spec,
                PageRequestCompat.of(pageable, Sort.by(Sort.Direction.ASC, "dueDate")));
        return PageResponse.from(page, StudyTaskResponse::from);
    }

    /** GET /api/v1/study-tasks/{id} — owner only (others → 404). */
    @Transactional(readOnly = true)
    public StudyTaskResponse getTaskById(String email, UUID taskId) {
        User student = requireStudent(email);
        StudyTask task = requireOwnTask(student, taskId);
        return StudyTaskResponse.from(task);
    }

    // ------------------------------------------------------------------
    // Update / status / delete
    // ------------------------------------------------------------------

    /** PUT /api/v1/study-tasks/{id} — owner only; assignment data untouched. */
    @Transactional
    public StudyTaskResponse updateTask(String email, UUID taskId,
                                        UpdateStudyTaskRequest request) {
        User student = requireStudent(email);
        StudyTask task = request.getReminderType() != null || request.getDueDate() != null
                ? studyTaskRepository.findByIdAndStudentId(taskId, student.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Study task not found: " + taskId))
                : requireOwnTask(student, taskId);

        if (request.getReminderType() != null) {
            task.setReminderType(request.getReminderType());
        }
        if (request.getTitle() != null && !request.getTitle().isBlank()) {
            task.setTitle(request.getTitle().trim());
        }
        if (request.getDescription() != null) {
            task.setDescription(request.getDescription());
        }
        if (request.getPriority() != null) {
            task.setPriority(request.getPriority());
        }
        if (request.getDueDate() != null) {
            task.setDueDate(request.getDueDate());
        }
        if (request.getEstimatedHours() != null) {
            if (request.getEstimatedHours().signum() <= 0) {
                throw new BadRequestException("Estimated hours must be greater than 0");
            }
            task.setEstimatedHours(request.getEstimatedHours());
        }
        // task.getAssignment() is never changed here — assignment data is
        // managed exclusively by AssignmentService (spec requirement).
        return StudyTaskResponse.from(studyTaskRepository.save(task));
    }

    /** PUT /api/v1/study-tasks/{id}/status — owner only, valid transitions. */
    @Transactional
    public StudyTaskResponse updateTaskStatus(String email, UUID taskId,
                                              UpdateStudyTaskStatusRequest request) {
        User student = requireStudent(email);
        StudyTask task = requireOwnTask(student, taskId);

        StudyTaskStatus target = request.getStatus();
        StudyTaskStatus current = task.getStatus();
        if (target == current) {
            throw new BusinessRuleException(
                    "Task is already in status " + target);
        }
        List<StudyTaskStatus> allowed = ALLOWED_TRANSITIONS.get(current);
        if (allowed == null || !allowed.contains(target)) {
            throw new BusinessRuleException(
                    "Invalid status transition " + current + " → " + target);
        }
        task.setStatus(target);
        task.setCompletedAt(target == StudyTaskStatus.COMPLETED ? LocalDateTime.now() : null);
        return StudyTaskResponse.from(studyTaskRepository.save(task));
    }

    /** PATCH /study-tasks/{id}/toggle-complete â€” owner only. */
    @Transactional
    public StudyTaskResponse toggleComplete(String email, UUID taskId) {
        User student = requireStudent(email);
        StudyTask task = requireOwnTask(student, taskId);
        boolean completed = task.getStatus() == StudyTaskStatus.COMPLETED;
        task.setStatus(completed ? StudyTaskStatus.TODO : StudyTaskStatus.COMPLETED);
        task.setCompletedAt(completed ? null : LocalDateTime.now());
        return StudyTaskResponse.from(studyTaskRepository.save(task));
    }

    /** DELETE /api/v1/study-tasks/{id} — owner only. */
    @Transactional
    public void deleteTask(String email, UUID taskId) {
        User student = requireStudent(email);
        StudyTask task = requireOwnTask(student, taskId);
        studyTaskRepository.delete(task);
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private User requireStudent(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User not found: email=" + email));
        if (user.getRole() != Role.STUDENT) {
            throw new ForbiddenException("Study tasks belong to student accounts");
        }
        return user;
    }

    /** Own task or 404 — foreign tasks must not even be discoverable. */
    private StudyTask requireOwnTask(User student, UUID taskId) {
        StudyTask task = studyTaskRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Study task not found: " + taskId));
        if (task.getStudent() == null
                || !student.getId().equals(task.getStudent().getId())) {
            throw new ResourceNotFoundException("Study task not found: " + taskId);
        }
        return task;
    }

    private Pageable resolvePageable(String sort, Pageable fallback) {
        if (sort == null || sort.isBlank()) {
            return fallback;
        }
        String[] parts = sort.split(",");
        String field = parts[0].trim();
        if (!SORTABLE_FIELDS.contains(field)) {
            throw new BadRequestException(
                    "Cannot sort by '" + field + "' (allowed: " + SORTABLE_FIELDS + ")");
        }
        Sort.Direction direction = parts.length > 1
                && "desc".equalsIgnoreCase(parts[1].trim())
                ? Sort.Direction.DESC : Sort.Direction.ASC;
        return PageRequestCompat.of(fallback, Sort.by(direction, field));
    }

    /** Rebuilds a Pageable with a different Sort, keeping page/size. */
    private static final class PageRequestCompat {
        private PageRequestCompat() {
        }

        static Pageable of(Pageable source, Sort sort) {
            return org.springframework.data.domain.PageRequest.of(
                    source.getPageNumber(), source.getPageSize(), sort);
        }
    }
}
