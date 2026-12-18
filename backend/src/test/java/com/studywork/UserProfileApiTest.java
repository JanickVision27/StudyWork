package com.studywork;

import com.jayway.jsonpath.JsonPath;
import com.studywork.entity.User;
import com.studywork.enums.AccountStatus;
import com.studywork.enums.Role;
import com.studywork.repository.UserRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.test.context.support.WithMockUser;

import java.util.Base64;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.UUID;
import java.util.stream.Stream;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class UserProfileApiTest {
    private static final String EMAIL = "profile-api-test@studywork.test";
    private static final Path UPLOAD_DIRECTORY = Path.of(
            "target", "profile-api-test-uploads-" + UUID.randomUUID());
    private static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+j8l8AAAAASUVORK5CYII=");

    @DynamicPropertySource
    static void configureUploadDirectory(DynamicPropertyRegistry registry) {
        registry.add("app.uploads.directory", () -> UPLOAD_DIRECTORY.toString());
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository users;

    @Test
    @WithMockUser(username = EMAIL, roles = "TEACHER")
    void updateProfileAcceptsContactAndDepartmentDetails() throws Exception {
        createUser();

        mockMvc.perform(put("/api/v1/users/profile")
                        .contentType("application/json")
                        .content("""
                                {
                                  "phoneNumber":"+91 9876543210",
                                  "bio":"Profile API test",
                                  "department":"Quality Engineering",
                                  "dateOfBirth":null,
                                  "yearsOfExperience":null
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.phoneNumber").value("+91 9876543210"))
                .andExpect(jsonPath("$.data.bio").value("Profile API test"))
                .andExpect(jsonPath("$.data.department").value("Quality Engineering"));
    }

    @Test
    @WithMockUser(username = EMAIL, roles = "TEACHER")
    void uploadedAvatarIsServedFromItsReturnedUploadsUrl() throws Exception {
        createUser();
        MockMultipartFile file = new MockMultipartFile("file", "avatar.png", "image/png", PNG);
        MockMultipartHttpServletRequestBuilder upload = multipart("/api/v1/users/profile/avatar").file(file);

        MvcResult avatarResponse = mockMvc.perform(upload)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();

        String avatarUrl = JsonPath.parse(avatarResponse.getResponse().getContentAsString())
                .read("$.data.avatarUrl");
        mockMvc.perform(get(avatarUrl))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(response -> assertArrayEquals(PNG, response.getResponse().getContentAsByteArray()));
    }

    private void createUser() {
        User user = new User();
        user.setFullName("Profile API Test");
        user.setEmail(EMAIL);
        user.setPassword("not-used-by-this-test");
        user.setRole(Role.TEACHER);
        user.setAccountStatus(AccountStatus.APPROVED);
        user.setEmailVerified(true);
        users.saveAndFlush(user);
    }

    @AfterAll
    static void removeUploadedTestFiles() throws IOException {
        if (!Files.exists(UPLOAD_DIRECTORY)) return;
        try (Stream<Path> paths = Files.walk(UPLOAD_DIRECTORY)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }
}
