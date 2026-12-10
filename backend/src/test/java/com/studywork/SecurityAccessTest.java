package com.studywork;

import com.jayway.jsonpath.JsonPath;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * STEP 20 — Security & access-control enforcement matrix.
 *
 * <p>Verifies, through the full HTTP stack, that every class of violation
 * returns the documented status:</p>
 * <ul>
 *   <li>no JWT / invalid JWT / expired JWT → <b>401</b></li>
 *   <li>Student A touching Student B's private tasks/submissions → <b>404</b>
 *       (no existence leak)</li>
 *   <li>Teacher A modifying Teacher B's classroom/assignment → <b>403</b></li>
 *   <li>Unenrolled student reading classroom content → <b>403</b></li>
 *   <li>role violations (student creates classroom / grades / edits
 *       assignments) → <b>403</b></li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityAccessTest {

    private static final String TEACHER_CODE = "TEST-TEACHER-CODE";
    /** Must match {@code app.jwt.secret} in application-test.properties. */
    private static final String TEST_JWT_SECRET =
            "test-secret-key-for-unit-tests-0123456789abcdef";

    @Autowired
    private MockMvc mockMvc;

    private record Auth(String token, String email, String id) {
    }

    private Auth studentA;
    private Auth studentB;
    private Auth unenrolledStudent;
    private Auth teacherA;
    private Auth teacherB;

    private String classroomA;
    private String assignmentA;
    private String classroomB;
    private String assignmentB;
    private String taskB;
    private String submissionB;

    private static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@studywork.test";
    }

    private Auth register(String role, String name) throws Exception {
        String email = uniqueEmail();
        String body = """
                {"name":"%s","email":"%s","password":"password123","role":"%s"%s}
                """.formatted(name, email, role,
                "TEACHER".equals(role)
                        ? ",\"invitationCode\":\"" + TEACHER_CODE + "\"" : "");
        String response = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return new Auth(
                JsonPath.parse(response).read("$.data.token", String.class),
                JsonPath.parse(response).read("$.data.user.email", String.class),
                JsonPath.parse(response).read("$.data.user.id", String.class));
    }

    private String createClassroom(Auth teacher) throws Exception {
        String response = mockMvc.perform(post("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"Sec-" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.parse(response).read("$.data.id", String.class);
    }

    private String createAssignment(Auth teacher, String classroomId) throws Exception {
        String response = mockMvc.perform(
                        post("/api/v1/assignments/classroom/" + classroomId)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Sec assignment\",\"totalMarks\":40,"
                                + "\"dueDate\":\""
                                + LocalDate.now().plusDays(4) + "T23:59:00\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.parse(response).read("$.data.id", String.class);
        mockMvc.perform(post("/api/v1/assignments/" + id + "/publish")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk());
        return id;
    }

    @BeforeEach
    void setup() throws Exception {
        studentA = register("STUDENT", "Student A");
        studentB = register("STUDENT", "Student B");
        unenrolledStudent = register("STUDENT", "Outsider");
        teacherA = register("TEACHER", "Teacher A");
        teacherB = register("TEACHER", "Teacher B");

        classroomA = createClassroom(teacherA);
        assignmentA = createAssignment(teacherA, classroomA);
        classroomB = createClassroom(teacherB);
        assignmentB = createAssignment(teacherB, classroomB);

        // student B joins classroom B, creates a task, submits the assignment
        String joinCodeB = getJoinCode(teacherB, classroomB);
        join(studentB, joinCodeB);

        String task = mockMvc.perform(post("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + studentB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"B private task\",\"estimatedHours\":1}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        taskB = JsonPath.parse(task).read("$.data.id", String.class);

        String sub = mockMvc.perform(post("/api/v1/submissions/assignment/" + assignmentB)
                        .header("Authorization", "Bearer " + studentB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textResponse\":\"my answer\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        submissionB = JsonPath.parse(sub).read("$.data.id", String.class);
    }

    private String getJoinCode(Auth teacher, String classroomId) throws Exception {
        String list = mockMvc.perform(get("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.parse(list)
                .read("$.data[?(@.id == '" + classroomId + "')].joinCode",
                        java.util.List.class).get(0).toString();
    }

    private void join(Auth student, String code) throws Exception {
        mockMvc.perform(post("/api/v1/classrooms/join")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinCode\":\"" + code + "\"}"))
                .andExpect(status().isOk());
    }

    // ==================================================================
    // Authentication: no / invalid / expired JWT → 401
    // ==================================================================

    @Test
    void missingJwtReturns401OnProtectedEndpoints() throws Exception {
        mockMvc.perform(get("/api/v1/classrooms"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
        mockMvc.perform(get("/api/v1/study-tasks"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/dashboard/student"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/ai/study-plans/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startDate\":\"2026-12-11\",\"endDate\":\"2026-12-13\","
                                + "\"availableHoursPerDay\":2}"))
                .andExpect(status().isUnauthorized());
        // public endpoints stay reachable
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"x@y.test\",\"password\":\"password123\"}"))
                .andExpect(status().isUnauthorized()); // bad creds, not 401-missing-jwt
    }

    @Test
    void invalidJwtReturns401() throws Exception {
        mockMvc.perform(get("/api/v1/classrooms")
                        .header("Authorization", "Bearer not-a-jwt-at-all"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
        mockMvc.perform(get("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
        // wrong signature (tampered token)
        String forged = studentA.token().substring(0, studentA.token().length() - 2) + "xx";
        mockMvc.perform(get("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + forged))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredJwtReturns401() throws Exception {
        // Same secret/claims shape as JwtService, but expired an hour ago.
        String expired = Jwts.builder()
                .subject(studentA.email())
                .claim("userId", studentA.id())
                .claim("role", "STUDENT")
                .issuedAt(new Date(System.currentTimeMillis()
                        - TimeUnit.HOURS.toMillis(2)))
                .expiration(new Date(System.currentTimeMillis()
                        - TimeUnit.HOURS.toMillis(1)))
                .signWith(Keys.hmacShaKeyFor(
                        TEST_JWT_SECRET.getBytes(StandardCharsets.UTF_8)),
                        Jwts.SIG.HS256)
                .compact();
        mockMvc.perform(get("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
        mockMvc.perform(get("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized());
    }

    // ==================================================================
    // Student A → Student B's private resources → 404
    // ==================================================================

    @Test
    void studentCannotTouchOtherStudentsTasksAndSubmissions() throws Exception {
        // tasks: read
        mockMvc.perform(get("/api/v1/study-tasks/" + taskB)
                        .header("Authorization", "Bearer " + studentA.token()))
                .andExpect(status().isNotFound());
        // tasks: update / status / delete
        mockMvc.perform(put("/api/v1/study-tasks/" + taskB)
                        .header("Authorization", "Bearer " + studentA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"hacked\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/v1/study-tasks/" + taskB + "/status")
                        .header("Authorization", "Bearer " + studentA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/study-tasks/" + taskB)
                        .header("Authorization", "Bearer " + studentA.token()))
                .andExpect(status().isNotFound());
        // task still intact for its owner
        mockMvc.perform(get("/api/v1/study-tasks/" + taskB)
                        .header("Authorization", "Bearer " + studentB.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("B private task"));

        // submissions: read / attempts / resubmit
        mockMvc.perform(get("/api/v1/submissions/" + submissionB)
                        .header("Authorization", "Bearer " + studentA.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/submissions/" + submissionB + "/attempts")
                        .header("Authorization", "Bearer " + studentA.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/submissions/" + submissionB + "/resubmit")
                        .header("Authorization", "Bearer " + studentA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textResponse\":\"overwrite\"}"))
                .andExpect(status().isNotFound());
    }

    // ==================================================================
    // Teacher A → Teacher B's content → 403
    // ==================================================================

    @Test
    void teacherCannotModifyAnotherTeachersClassroomOrAssignment() throws Exception {
        // classroom mutations
        mockMvc.perform(put("/api/v1/classrooms/" + classroomB)
                        .header("Authorization", "Bearer " + teacherA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"stolen\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
        mockMvc.perform(delete("/api/v1/classrooms/" + classroomB)
                        .header("Authorization", "Bearer " + teacherA.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/classrooms/" + classroomB + "/members")
                        .header("Authorization", "Bearer " + teacherA.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/classrooms/" + classroomB
                        + "/members/" + studentB.id())
                        .header("Authorization", "Bearer " + teacherA.token()))
                .andExpect(status().isForbidden());
        // assignment mutations
        mockMvc.perform(put("/api/v1/assignments/" + assignmentB)
                        .header("Authorization", "Bearer " + teacherA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"hijacked\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/assignments/" + assignmentB + "/publish")
                        .header("Authorization", "Bearer " + teacherA.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/assignments/" + assignmentB + "/archive")
                        .header("Authorization", "Bearer " + teacherA.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/assignments/" + assignmentB)
                        .header("Authorization", "Bearer " + teacherA.token()))
                .andExpect(status().isForbidden());
        // teacher B's content untouched
        mockMvc.perform(get("/api/v1/assignments/" + assignmentB)
                        .header("Authorization", "Bearer " + teacherB.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Sec assignment"));
    }

    // ==================================================================
    // Unenrolled student → classroom content → 403 (drafts → 404)
    // ==================================================================

    @Test
    void unenrolledStudentCannotAccessClassroomContent() throws Exception {
        mockMvc.perform(get("/api/v1/classrooms/" + classroomB)
                        .header("Authorization", "Bearer " + unenrolledStudent.token()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
        mockMvc.perform(get("/api/v1/classrooms/" + classroomB + "/members")
                        .header("Authorization", "Bearer " + unenrolledStudent.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/assignments/classroom/" + classroomB)
                        .header("Authorization", "Bearer " + unenrolledStudent.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/assignments/" + assignmentB)
                        .header("Authorization", "Bearer " + unenrolledStudent.token()))
                .andExpect(status().isForbidden());
        // cannot submit to it either
        mockMvc.perform(post("/api/v1/submissions/assignment/" + assignmentB)
                        .header("Authorization", "Bearer " + unenrolledStudent.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textResponse\":\"sneaky\"}"))
                .andExpect(status().isForbidden());
        // and cannot use AI features on it
        mockMvc.perform(post("/api/v1/ai/assignments/" + assignmentB + "/explain")
                        .header("Authorization", "Bearer " + unenrolledStudent.token()))
                .andExpect(status().isForbidden());
    }

    // ==================================================================
    // Role violations → 403
    // ==================================================================

    @Test
    void roleViolationsReturn403() throws Exception {
        // student creates classroom
        mockMvc.perform(post("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + studentA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"nope\"}"))
                .andExpect(status().isForbidden());
        // student joins a classroom as if a teacher? join is student-only —
        // teacher trying to join:
        mockMvc.perform(post("/api/v1/classrooms/join")
                        .header("Authorization", "Bearer " + teacherA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinCode\":\"ABCDEFGH\"}"))
                .andExpect(status().isForbidden());
        // student modifies an assignment
        mockMvc.perform(put("/api/v1/assignments/" + assignmentA)
                        .header("Authorization", "Bearer " + studentA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"changed\"}"))
                .andExpect(status().isForbidden());
        // student tries to grade (change marks)
        mockMvc.perform(post("/api/v1/feedback/" + submissionB)
                        .header("Authorization", "Bearer " + studentA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":40,\"comments\":\"free grade\"}"))
                .andExpect(status().isForbidden());
        // student opens the teacher dashboard
        mockMvc.perform(get("/api/v1/dashboard/teacher")
                        .header("Authorization", "Bearer " + studentA.token()))
                .andExpect(status().isForbidden());
        // teacher opens the student dashboard
        mockMvc.perform(get("/api/v1/dashboard/student")
                        .header("Authorization", "Bearer " + teacherA.token()))
                .andExpect(status().isForbidden());
        // teacher cannot create study tasks / use student AI endpoints
        mockMvc.perform(post("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + teacherA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"x\",\"estimatedHours\":1}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/ai/study-plans/generate")
                        .header("Authorization", "Bearer " + teacherA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startDate\":\"2026-12-11\",\"endDate\":\"2026-12-13\","
                                + "\"availableHoursPerDay\":2}"))
                .andExpect(status().isForbidden());
    }

    // ==================================================================
    // Students cannot see each other's classrooms list content either
    // ==================================================================

    @Test
    void classroomListIsScopedToCaller() throws Exception {
        String listB = mockMvc.perform(get("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + studentB.token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        java.util.List<String> ids =
                JsonPath.<java.util.List<String>>read(listB, "$.data[*].id");
        org.assertj.core.api.Assertions.assertThat(ids).contains(classroomB);

        String listA = mockMvc.perform(get("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + studentA.token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        java.util.List<String> idsA =
                JsonPath.<java.util.List<String>>read(listA, "$.data[*].id");
        // student A is enrolled in nothing → empty; never sees B's room
        org.assertj.core.api.Assertions.assertThat(idsA)
                .doesNotContain(classroomB)
                .isEmpty();
        // teacher A only sees own room
        String listT = mockMvc.perform(get("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + teacherA.token()))
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(
                JsonPath.<java.util.List<String>>read(listT, "$.data[*].id"))
                .containsExactly(classroomA);
    }
}
