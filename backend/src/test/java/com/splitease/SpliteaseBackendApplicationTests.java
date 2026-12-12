package com.splitease;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class SpliteaseBackendApplicationTests {

    private static final String JWT_SECRET = "integration-test-secret-value-at-least-32-bytes";

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("splitease_v2")
            .withUsername("test")
            .withPassword("test-password");

    @Autowired private ApplicationContext applicationContext;
    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("DB_URL", MYSQL::getJdbcUrl);
        registry.add("DB_USERNAME", MYSQL::getUsername);
        registry.add("DB_PASSWORD", MYSQL::getPassword);
        registry.add("JWT_SECRET", () -> JWT_SECRET);
    }

    @Test
    void contextLoads() {
        assertThat(applicationContext).isNotNull();
    }

    @Test
    void authRegisterLoginWrongPasswordAndUnauthorizedMe() throws Exception {
        String email = uniqueEmail();
        String password = "correct-password";
        register("Auth User", email, password);

        mockMvc.perform(apiPost("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        mockMvc.perform(apiPost("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", "wrong-password"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));

        mockMvc.perform(apiGet("/auth/me", null))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginAndRegisterReturn429AfterFiveFailedAttempts() throws Exception {
        String loginEmail = uniqueEmail();
        for (int attempt = 0; attempt < 5; attempt++) {
            mockMvc.perform(apiPost("/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("email", loginEmail, "password", "wrong-password"))))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(apiPost("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", loginEmail, "password", "wrong-password"))))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("TOO_MANY_ATTEMPTS"));

        String resetEmail = uniqueEmail();
        register("Reset User", resetEmail, "valid-password");
        for (int attempt = 0; attempt < 4; attempt++) {
            mockMvc.perform(apiPost("/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("email", resetEmail, "password", "wrong-password"))))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(apiPost("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", resetEmail, "password", "valid-password"))))
                .andExpect(status().isOk());
        for (int attempt = 0; attempt < 5; attempt++) {
            mockMvc.perform(apiPost("/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("email", resetEmail, "password", "wrong-password"))))
                    .andExpect(status().isUnauthorized());
        }

        String registerEmail = uniqueEmail();
        register("Rate Limit User", registerEmail, "valid-password");
        for (int attempt = 0; attempt < 5; attempt++) {
            mockMvc.perform(apiPost("/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of(
                                    "name", "Rate Limit User",
                                    "email", registerEmail,
                                    "password", "valid-password"))))
                    .andExpect(status().isConflict());
        }
        mockMvc.perform(apiPost("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "name", "Rate Limit User",
                                "email", registerEmail,
                                "password", "valid-password"))))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("TOO_MANY_ATTEMPTS"));
    }

    @Test
    void groupExpenseAndSettlementHappyPathUpdatesBalances() throws Exception {
        TestUser alice = register("Alice", uniqueEmail(), "password-alice");
        TestUser bob = register("Bob", uniqueEmail(), "password-bob");

        MvcResult groupResult = mockMvc.perform(apiPost("/v1/groups")
                        .header("Authorization", bearer(alice.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Integration group", "description", "Test group"))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode group = objectMapper.readTree(groupResult.getResponse().getContentAsString());
        long groupId = group.get("id").asLong();

        mockMvc.perform(apiPost("/v1/groups/join")
                        .header("Authorization", bearer(bob.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("inviteCode", group.get("inviteCode").asText()))))
                .andExpect(status().isOk());

        MvcResult expenseResult = mockMvc.perform(apiPost("/v1/groups/" + groupId + "/expenses")
                        .header("Authorization", bearer(alice.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "description", "Shared lunch",
                                "totalAmount", new BigDecimal("100.00"),
                                "splitType", "EQUAL",
                                "category", "Food",
                                "paidBy", alice.id(),
                                "splits", List.of(
                                        Map.of("userId", alice.id()),
                                        Map.of("userId", bob.id()))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.createdBy.id").value(alice.id()))
                .andReturn();
        assertThat(objectMapper.readTree(expenseResult.getResponse().getContentAsString())
                .get("totalAmount").decimalValue()).isEqualByComparingTo("100.00");

        assertBalance(groupId, alice.token(), alice.id(), "50.00");
        assertBalance(groupId, alice.token(), bob.id(), "-50.00");

        mockMvc.perform(apiPost("/v1/groups/" + groupId + "/settlements")
                        .header("Authorization", bearer(bob.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "payerId", bob.id(),
                                "payeeId", alice.id(),
                                "amount", new BigDecimal("50.00")))))
                .andExpect(status().isOk());

        assertBalance(groupId, alice.token(), alice.id(), "0.00");
        assertBalance(groupId, alice.token(), bob.id(), "0.00");
    }

    @Test
    void nonMemberCannotReadOrWriteAnotherGroupsExpenses() throws Exception {
        TestUser alice = register("Alice", uniqueEmail(), "password-alice");
        TestUser bob = register("Bob", uniqueEmail(), "password-bob");

        MvcResult groupResult = mockMvc.perform(apiPost("/v1/groups")
                        .header("Authorization", bearer(alice.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Private group"))))
                .andExpect(status().isOk())
                .andReturn();
        long groupId = objectMapper.readTree(groupResult.getResponse().getContentAsString())
                .get("id").asLong();

        mockMvc.perform(apiGet("/v1/groups/" + groupId + "/expenses", bob.token()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_MEMBER"));

        mockMvc.perform(apiPost("/v1/groups/" + groupId + "/expenses")
                        .header("Authorization", bearer(bob.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "description", "Unauthorized expense",
                                "totalAmount", new BigDecimal("10.00"),
                                "splitType", "EQUAL",
                                "category", "Food",
                                "paidBy", alice.id(),
                                "splits", List.of(Map.of("userId", alice.id()))))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_MEMBER"));
    }

    @Test
    void groupMembersCanListGroupsAndReadGroupDetails() throws Exception {
        TestUser alice = register("Alice", uniqueEmail(), "password-alice");
        MvcResult groupResult = mockMvc.perform(apiPost("/v1/groups")
                        .header("Authorization", bearer(alice.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Listed group", "description", "Group details"))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode group = objectMapper.readTree(groupResult.getResponse().getContentAsString());
        long groupId = group.get("id").asLong();

        mockMvc.perform(apiGet("/v1/groups", alice.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Listed group"))
                .andExpect(jsonPath("$[0].memberCount").value(1));

        mockMvc.perform(apiGet("/v1/groups/" + groupId, alice.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Listed group"))
                .andExpect(jsonPath("$.members[0].email").value(alice.email()));
    }

    @Test
    void groupJoinRejectsInvalidCodesAndDuplicateMembership() throws Exception {
        TestUser alice = register("Alice", uniqueEmail(), "password-alice");
        TestUser bob = register("Bob", uniqueEmail(), "password-bob");
        MvcResult groupResult = mockMvc.perform(apiPost("/v1/groups")
                        .header("Authorization", bearer(alice.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Invite group"))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode group = objectMapper.readTree(groupResult.getResponse().getContentAsString());
        long groupId = group.get("id").asLong();

        mockMvc.perform(apiPost("/v1/groups/join")
                        .header("Authorization", bearer(bob.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("inviteCode", "INVALID1"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("GROUP_NOT_FOUND"));

        mockMvc.perform(apiPost("/v1/groups/join")
                        .header("Authorization", bearer(alice.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("inviteCode", group.get("inviteCode").asText()))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_MEMBER"));

        mockMvc.perform(apiGet("/v1/groups/" + groupId, bob.token()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_MEMBER"));
    }

    @Test
    void apiDocsAreProtectedWhenDocsAreDisabled() throws Exception {
        mockMvc.perform(apiGet("/v3/api-docs", null))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(apiGet("/swagger-ui.html", null))
                .andExpect(status().isUnauthorized());
    }

    private TestUser register(String name, String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(apiPost("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", name, "email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        return new TestUser(response.get("user").get("id").asLong(),
                email, response.get("token").asText());
    }

    private void assertBalance(long groupId, String token, long userId, String expected) throws Exception {
        MvcResult result = mockMvc.perform(apiGet("/v1/groups/" + groupId + "/balances", token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode members = objectMapper.readTree(result.getResponse().getContentAsString()).get("members");
        JsonNode member = null;
        for (JsonNode candidate : members) {
            if (candidate.get("userId").asLong() == userId) {
                member = candidate;
                break;
            }
        }
        assertThat(member).isNotNull();
        assertThat(member.get("netBalance").decimalValue()).isEqualByComparingTo(expected);
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private static String uniqueEmail() {
        return "test-" + UUID.randomUUID() + "@example.com";
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private static MockHttpServletRequestBuilder apiPost(String path) {
        return post("/api" + path).contextPath("/api").servletPath(path);
    }

    private static MockHttpServletRequestBuilder apiGet(String path, String token) {
        MockHttpServletRequestBuilder request = get("/api" + path).contextPath("/api").servletPath(path);
        return token == null ? request : request.header("Authorization", bearer(token));
    }

    private record TestUser(long id, String email, String token) {
    }
}
