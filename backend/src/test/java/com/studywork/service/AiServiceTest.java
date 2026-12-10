package com.studywork.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.studywork.ai.AiPromptService;
import com.studywork.ai.AiResponseParser;
import com.studywork.ai.AiResponseValidator;
import com.studywork.ai.GeminiClient;
import com.studywork.dto.ai.AiPlanItemDto;
import com.studywork.dto.ai.AiPlanPayload;
import com.studywork.dto.ai.AssignmentBreakdownResponse;
import com.studywork.dto.ai.AssignmentExplanationResponse;
import com.studywork.dto.request.GenerateStudyPlanRequest;
import com.studywork.dto.response.StudyPlanResponse;
import com.studywork.entity.Assignment;
import com.studywork.entity.Classroom;
import com.studywork.entity.StudyTask;
import com.studywork.entity.StudyPlan;
import com.studywork.entity.StudyPlanItem;
import com.studywork.entity.User;
import com.studywork.enums.AssignmentStatus;
import com.studywork.enums.Role;
import com.studywork.enums.StudyPlanStatus;
import com.studywork.enums.StudyTaskPriority;
import com.studywork.enums.StudyTaskStatus;
import com.studywork.exception.AiServiceException;
import com.studywork.exception.BusinessRuleException;
import com.studywork.exception.ForbiddenException;
import com.studywork.exception.ResourceNotFoundException;
import com.studywork.repository.AssignmentRepository;
import com.studywork.repository.ClassMemberRepository;
import com.studywork.repository.StudyPlanItemRepository;
import com.studywork.repository.StudyPlanRepository;
import com.studywork.repository.StudyTaskRepository;
import com.studywork.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * STEP 21 — unit tests for {@link AiService} with a MOCKED Gemini client
 * (no network, no API key required).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AiServiceTest {

    @Mock
    private GeminiClient geminiClient;
    @Mock
    private UserRepository userRepository;
    @Mock
    private AssignmentRepository assignmentRepository;
    @Mock
    private ClassMemberRepository classMemberRepository;
    @Mock
    private StudyTaskRepository studyTaskRepository;
    @Mock
    private StudyPlanRepository studyPlanRepository;
    @Mock
    private StudyPlanItemRepository studyPlanItemRepository;

    private AiService service;

    private final java.util.List<StudyPlanItem> savedPlanItems = new java.util.ArrayList<>();
    private User student;
    private User outsider;
    private Classroom room;
    private Assignment published;
    private Assignment draft;

    @BeforeEach
    void setUp() {
        // Real prompt/parser/validator — only the HTTP client is mocked.
        service = new AiService(geminiClient, new AiPromptService(),
                new AiResponseParser(new ObjectMapper().findAndRegisterModules()),
                new AiResponseValidator(), userRepository, assignmentRepository,
                classMemberRepository, studyTaskRepository, studyPlanRepository,
                studyPlanItemRepository);

        student = user("s@study.test", Role.STUDENT);
        outsider = user("o@study.test", Role.STUDENT);

        room = new Classroom();
        room.setId(UUID.randomUUID());
        room.setClassName("Room");
        room.setJoinCode("AAAAAAA");
        room.setActive(true);

        published = assignment(AssignmentStatus.PUBLISHED);
        draft = assignment(AssignmentStatus.DRAFT);
        when(classMemberRepository.existsByClassroomAndStudent(eq(room), any()))
                .thenReturn(true);

        when(studyPlanRepository.save(any())).thenAnswer(inv -> {
            StudyPlan p = inv.getArgument(0);
            if (p.getId() == null) {
                p.setId(UUID.randomUUID());
            }
            return p;
        });
        when(studyPlanItemRepository.save(any())).thenAnswer(inv -> {
            StudyPlanItem i = inv.getArgument(0);
            if (i.getId() == null) {
                i.setId(UUID.randomUUID());
            }
            savedPlanItems.add(i);
            return i;
        });
        // toPlanResponse() re-reads items from the repository
        when(studyPlanItemRepository.findByStudyPlanId(any()))
                .thenAnswer(inv -> java.util.List.copyOf(savedPlanItems));
    }

    private User user(String email, Role role) {
        User u = new User();
        u.setId(UUID.randomUUID());
        u.setEmail(email);
        u.setFullName(email);
        u.setRole(role);
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(u));
        return u;
    }

    private Assignment assignment(AssignmentStatus status) {
        Assignment a = new Assignment();
        a.setId(UUID.randomUUID());
        a.setClassroom(room);
        a.setTitle("Essay");
        a.setStatus(status);
        a.setTotalMarks(new BigDecimal("50"));
        when(assignmentRepository.findById(a.getId())).thenReturn(Optional.of(a));
        return a;
    }

    private StudyTask task(String title) {
        StudyTask t = new StudyTask();
        t.setId(UUID.randomUUID());
        t.setStudent(student);
        t.setTitle(title);
        t.setStatus(StudyTaskStatus.TODO);
        t.setPriority(StudyTaskPriority.HIGH);
        t.setEstimatedHours(new BigDecimal("2"));
        return t;
    }

    private void stubAi(String json) {
        when(geminiClient.generateContent(
                anyString(), anyString(), anyBoolean())).thenReturn(json);
    }

    private GenerateStudyPlanRequest planRequest(LocalDate start, LocalDate end,
                                                 String hours) {
        GenerateStudyPlanRequest r = new GenerateStudyPlanRequest();
        r.setStartDate(start);
        r.setEndDate(end);
        r.setAvailableHoursPerDay(new BigDecimal(hours));
        return r;
    }

    // ==================================================================
    // Explanation
    // ==================================================================

    @Test
    void explanationParsesStructuredResponse() {
        stubAi("""
                {"simpleExplanation":"Write a short essay.",
                 "mainObjective":"Practice argumentation.",
                 "importantRequirements":["3 sources"],
                 "expectedDeliverables":["1000 words"],
                 "importantConstraints":["Chicago style"],
                 "suggestedApproach":"Outline first",
                 "potentiallyConfusingParts":["What is a source?"]}
                """);

        AssignmentExplanationResponse response = service.explainAssignment(
                "s@study.test", published.getId());

        assertThat(response.getSimpleExplanation()).isEqualTo("Write a short essay.");
        assertThat(response.getMainObjective()).isEqualTo("Practice argumentation.");
        assertThat(response.getImportantRequirements()).containsExactly("3 sources");
        assertThat(response.getSuggestedApproach()).isEqualTo("Outline first");
        verify(geminiClient).generateContent(anyString(), anyString(), eq(true));
    }

    @Test
    void explanationRequiresEnrollment() {
        when(classMemberRepository.existsByClassroomAndStudent(eq(room), any()))
                .thenReturn(false);
        assertThatThrownBy(() -> service.explainAssignment(
                "s@study.test", published.getId()))
                .isInstanceOf(ForbiddenException.class);
        verify(geminiClient, never()).generateContent(any(), any(), anyBoolean());
    }

    @Test
    void explanationHidesDraftAssignments() {
        assertThatThrownBy(() -> service.explainAssignment(
                "s@study.test", draft.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(geminiClient, never()).generateContent(any(), any(), anyBoolean());
    }

    // ==================================================================
    // Breakdown
    // ==================================================================

    @Test
    void breakdownParsesSuggestionsWithoutSavingAnything() {
        stubAi("""
                {"suggestions":[
                  {"title":"Read chapter 3","description":"skim",
                   "suggestedPriority":"HIGH","estimatedHours":1.5,"suggestedOrder":1},
                  {"title":"Draft outline","description":"list",
                   "suggestedPriority":"MEDIUM","estimatedHours":2,"suggestedOrder":2}]}
                """);

        AssignmentBreakdownResponse response = service.breakdownAssignment(
                "s@study.test", published.getId());

        assertThat(response.getSuggestions()).hasSize(2);
        assertThat(response.getSuggestions().get(0).getTitle())
                .isEqualTo("Read chapter 3");
        assertThat(response.getSuggestions().get(0).getEstimatedHours())
                .isEqualByComparingTo("1.5");
        assertThat(response.getSuggestions().get(0).getSuggestedOrder()).isEqualTo(1);
        // NO auto-save of any kind
        verify(studyTaskRepository, never()).save(any());
        verify(studyPlanRepository, never()).save(any());
    }

    @Test
    void breakdownRejectsInvalidAiSuggestions() {
        // empty suggestions
        stubAi("{\"suggestions\":[]}");
        assertThatThrownBy(() -> service.breakdownAssignment(
                "s@study.test", published.getId()))
                .isInstanceOf(BusinessRuleException.class);

        // negative hours
        stubAi("{\"suggestions\":[{\"title\":\"t\",\"estimatedHours\":-1,"
                + "\"suggestedPriority\":\"LOW\",\"suggestedOrder\":1}]}");
        assertThatThrownBy(() -> service.breakdownAssignment(
                "s@study.test", published.getId()))
                .isInstanceOf(BusinessRuleException.class);
        verify(studyTaskRepository, never()).save(any());
    }

    // ==================================================================
    // Study plans
    // ==================================================================

    @Test
    void invalidAiJsonIsRejectedAsBusinessRule() {
        stubAi("this is { not json");
        assertThatThrownBy(() -> service.explainAssignment(
                "s@study.test", published.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Could not understand the AI response");
    }

    @Test
    void missingRequiredAiFieldsAreRejected() {
        stubAi("{\"mainObjective\":\"only this field present\"}");
        assertThatThrownBy(() -> service.explainAssignment(
                "s@study.test", published.getId()))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void generatePlanSavesDraftWithValidatedItems() {
        StudyTask t1 = task("Master calculus");
        when(studyTaskRepository.findByStudentIdAndStatusIn(
                eq(student.getId()), anyList())).thenReturn(List.of(t1));
        when(classMemberRepository.findByStudentId(student.getId())).thenReturn(List.of());

        LocalDate start = LocalDate.now().plusDays(1);
        stubAi("""
                {"items":[{"taskId":"%s","scheduledDate":"%s",
                  "allocatedHours":1.5,"aiReason":"morning block"}]}
                """.formatted(t1.getId(), start));

        StudyPlanResponse response = service.generateStudyPlan(
                "s@study.test", planRequest(start, start.plusDays(2), "3"));

        assertThat(response.getStatus()).isEqualTo("DRAFT"); // response DTO status is a String
        assertThat(response.getStartDate()).isEqualTo(start);
        assertThat(response.getItems()).hasSize(1);
        assertThat(response.getItems().get(0).getTaskId()).isEqualTo(t1.getId());
        assertThat(response.getItems().get(0).getTaskTitle())
                .isEqualTo("Master calculus");
        assertThat(response.getItems().get(0).getAllocatedHours())
                .isEqualByComparingTo("1.5");
        verify(studyPlanRepository).save(any(StudyPlan.class));
        verify(studyPlanItemRepository).save(any(StudyPlanItem.class));
    }

    @Test
    void generatePlanRejectsForeignTaskIdsAndPersistsNothing() {
        StudyTask t1 = task("my task");
        when(studyTaskRepository.findByStudentIdAndStatusIn(
                eq(student.getId()), anyList())).thenReturn(List.of(t1));
        when(classMemberRepository.findByStudentId(student.getId())).thenReturn(List.of());

        LocalDate start = LocalDate.now().plusDays(1);
        stubAi("""
                {"items":[{"taskId":"%s","scheduledDate":"%s",
                  "allocatedHours":1,"aiReason":"fabricated"}]}
                """.formatted(UUID.randomUUID(), start));

        assertThatThrownBy(() -> service.generateStudyPlan(
                "s@study.test", planRequest(start, start.plusDays(2), "3")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("unknown or not-eligible");
        verify(studyPlanRepository, never()).save(any());
        verify(studyPlanItemRepository, never()).save(any());
    }

    @Test
    void generatePlanRejectsDailyHourOverload() {
        StudyTask t1 = task("task one");
        StudyTask t2 = task("task two");
        when(studyTaskRepository.findByStudentIdAndStatusIn(
                eq(student.getId()), anyList())).thenReturn(List.of(t1, t2));
        when(classMemberRepository.findByStudentId(student.getId())).thenReturn(List.of());

        LocalDate start = LocalDate.now().plusDays(1);
        // 1.5 + 0.7 = 2.2 > 2.0 daily limit
        stubAi("""
                {"items":[
                  {"taskId":"%s","scheduledDate":"%s","allocatedHours":1.5,"aiReason":"a"},
                  {"taskId":"%s","scheduledDate":"%s","allocatedHours":0.7,"aiReason":"b"}]}
                """.formatted(t1.getId(), start, t2.getId(), start));

        assertThatThrownBy(() -> service.generateStudyPlan(
                "s@study.test", planRequest(start, start.plusDays(2), "2")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("daily limit");
        verify(studyPlanRepository, never()).save(any());
    }

    @Test
    void generatePlanRejectsDateOutsideWindow() {
        StudyTask t1 = task("my task");
        when(studyTaskRepository.findByStudentIdAndStatusIn(
                eq(student.getId()), anyList())).thenReturn(List.of(t1));
        when(classMemberRepository.findByStudentId(student.getId())).thenReturn(List.of());

        LocalDate start = LocalDate.now().plusDays(1);
        stubAi("""
                {"items":[{"taskId":"%s","scheduledDate":"%s",
                  "allocatedHours":1,"aiReason":"x"}]}
                """.formatted(t1.getId(), start.plusDays(30)));

        assertThatThrownBy(() -> service.generateStudyPlan(
                "s@study.test", planRequest(start, start.plusDays(2), "3")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("outside the plan window");
        verify(studyPlanRepository, never()).save(any());
    }

    @Test
    void generatePlanWithoutPendingTasksFailsBeforeAiCall() {
        when(studyTaskRepository.findByStudentIdAndStatusIn(
                eq(student.getId()), anyList())).thenReturn(List.of());
        when(classMemberRepository.findByStudentId(student.getId())).thenReturn(List.of());

        LocalDate start = LocalDate.now().plusDays(1);
        assertThatThrownBy(() -> service.generateStudyPlan(
                "s@study.test", planRequest(start, start.plusDays(2), "3")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("No pending study tasks");
        verify(geminiClient, never()).generateContent(any(), any(), anyBoolean());
    }

    // ==================================================================
    // Gemini failure handling (client throws typed AI exceptions)
    // ==================================================================

    @Test
    void geminiApiFailurePropagatesUnchanged() {
        AiServiceException rateLimited = new AiServiceException(
                "Gemini rate limited", HttpStatus.TOO_MANY_REQUESTS);
        when(geminiClient.generateContent(anyString(), anyString(), anyBoolean()))
                .thenThrow(rateLimited);

        assertThatThrownBy(() -> service.explainAssignment(
                "s@study.test", published.getId()))
                .isSameAs(rateLimited)
                .isInstanceOf(AiServiceException.class)
                .satisfies(ex -> assertThat(
                        ((AiServiceException) ex).getStatus())
                        .isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
        verify(studyPlanRepository, never()).save(any());
    }

    @Test
    void geminiTimeoutPropagatesAs504() {
        AiServiceException timeout = new AiServiceException(
                "Gemini timed out", HttpStatus.GATEWAY_TIMEOUT);
        when(geminiClient.generateContent(anyString(), anyString(), anyBoolean()))
                .thenThrow(timeout);

        assertThatThrownBy(() -> service.breakdownAssignment(
                "s@study.test", published.getId()))
                .isSameAs(timeout)
                .satisfies(ex -> assertThat(
                        ((AiServiceException) ex).getStatus())
                        .isEqualTo(HttpStatus.GATEWAY_TIMEOUT));
    }

    @Test
    void planAccessIsOwnerScoped() {
        StudyPlan foreign = new StudyPlan();
        foreign.setId(UUID.randomUUID());
        foreign.setStudent(outsider);
        foreign.setStatus(StudyPlanStatus.DRAFT);
        when(studyPlanRepository.findById(foreign.getId()))
                .thenReturn(Optional.of(foreign));

        assertThatThrownBy(() -> service.approveStudyPlan(
                "s@study.test", foreign.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.getStudyPlan(
                "s@study.test", foreign.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(studyPlanRepository, never()).save(any());
    }
}
