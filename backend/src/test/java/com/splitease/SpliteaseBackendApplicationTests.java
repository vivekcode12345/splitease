package com.splitease;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.splitease.common.idempotency.IdempotencyRepository;
import com.splitease.activity.ActivityLogRepository;
import com.splitease.activity.ActivityLogService;
import com.splitease.activity.ActivityType;
import com.splitease.expense.ExpenseRepository;
import com.splitease.security.RefreshToken;
import com.splitease.security.RefreshTokenRepository;
import com.splitease.security.RefreshTokenService;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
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
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
    @Autowired private ExpenseRepository expenseRepository;
    @Autowired private IdempotencyRepository idempotencyRepository;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @Autowired private ActivityLogRepository activityLogRepository;
    @Autowired private ActivityLogService activityLogService;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private PlatformTransactionManager transactionManager;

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
    void expenseCanBeEditedWithVersionAndUpdatedByMetadata() throws Exception {
        TestUser alice = register("Edit Creator", uniqueEmail(), "password-alice");
        TestUser bob = register("Edit Member", uniqueEmail(), "password-bob");
        MvcResult groupResult = mockMvc.perform(apiPost("/v1/groups")
                        .header("Authorization", bearer(alice.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Editable group"))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode group = objectMapper.readTree(groupResult.getResponse().getContentAsString());
        long groupId = group.get("id").asLong();

        mockMvc.perform(apiPost("/v1/groups/join")
                        .header("Authorization", bearer(bob.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("inviteCode", group.get("inviteCode").asText()))))
                .andExpect(status().isOk());

        mockMvc.perform(apiPost("/v1/groups/" + groupId + "/expenses")
                        .header("Authorization", bearer(alice.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "description", "Original",
                                "totalAmount", new BigDecimal("100.00"),
                                "splitType", "EQUAL",
                                "category", "Food",
                                "paidBy", alice.id(),
                                "splits", List.of(Map.of("userId", alice.id()), Map.of("userId", bob.id()))))))
                .andExpect(status().isOk());

        MvcResult listResult = mockMvc.perform(apiGet("/v1/groups/" + groupId + "/expenses", alice.token()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode loadedExpense = objectMapper.readTree(listResult.getResponse().getContentAsString())
                .get("content").get(0);
        long expenseId = loadedExpense.get("id").asLong();
        long version = loadedExpense.get("version").asLong();

        mockMvc.perform(apiPut("/v1/groups/" + groupId + "/expenses/" + expenseId)
                        .header("Authorization", bearer(alice.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "description", "Updated",
                                "totalAmount", new BigDecimal("100.00"),
                                "splitType", "EXACT",
                                "category", "Travel",
                                "paidBy", bob.id(),
                                "version", version,
                                "splits", List.of(
                                        Map.of("userId", alice.id(), "owedAmount", new BigDecimal("40.00")),
                                        Map.of("userId", bob.id(), "owedAmount", new BigDecimal("60.00")))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Updated"))
                .andExpect(jsonPath("$.version").value(version + 1))
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedBy.id").value(alice.id()))
                .andExpect(jsonPath("$.updatedBy.name").value("Edit Creator"));
    }

    @Test
    void concurrentExpenseEditsWithSameVersionReturnOneSuccessAndOneConflict() throws Exception {
        TestUser alice = register("Concurrent Editor", uniqueEmail(), "password-alice");
        MvcResult groupResult = mockMvc.perform(apiPost("/v1/groups")
                        .header("Authorization", bearer(alice.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Concurrent edit group"))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode group = objectMapper.readTree(groupResult.getResponse().getContentAsString());
        long groupId = group.get("id").asLong();

        MvcResult expenseResult = mockMvc.perform(apiPost("/v1/groups/" + groupId + "/expenses")
                        .header("Authorization", bearer(alice.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "description", "Before concurrent edits",
                                "totalAmount", new BigDecimal("100.00"),
                                "splitType", "EQUAL",
                                "category", "Food",
                                "paidBy", alice.id(),
                                "splits", List.of(Map.of("userId", alice.id()))))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode createdExpense = objectMapper.readTree(expenseResult.getResponse().getContentAsString());
        long expenseId = createdExpense.get("id").asLong();
        long version = createdExpense.get("version").asLong();
        String requestBody = json(Map.of(
                "description", "Concurrent edit",
                "totalAmount", new BigDecimal("100.00"),
                "splitType", "EQUAL",
                "category", "Food",
                "paidBy", alice.id(),
                "version", version,
                "splits", List.of(Map.of("userId", alice.id()))));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<MvcResult> first = executor.submit(() -> performConcurrentEdit(
                    ready, start, groupId, expenseId, alice.token(), requestBody));
            Future<MvcResult> second = executor.submit(() -> performConcurrentEdit(
                    ready, start, groupId, expenseId, alice.token(), requestBody));

            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<MvcResult> results = List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
            assertThat(results.stream().map(result -> result.getResponse().getStatus()))
                    .containsExactlyInAnyOrder(200, 409);
            MvcResult conflict = results.stream()
                    .filter(result -> result.getResponse().getStatus() == 409)
                    .findFirst()
                    .orElseThrow();
            assertThat(objectMapper.readTree(conflict.getResponse().getContentAsString())
                    .get("code").asText()).isEqualTo("EXPENSE_VERSION_CONFLICT");
        } finally {
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    @RepeatedTest(5)
    void concurrentSettlementsCannotOverpay() throws Exception {
        TestUser alice = register("Settlement Payer", uniqueEmail(), "password-alice");
        TestUser bob = register("Settlement Payee", uniqueEmail(), "password-bob");
        MvcResult groupResult = mockMvc.perform(apiPost("/v1/groups")
                        .header("Authorization", bearer(alice.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Concurrent settlement group"))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode group = objectMapper.readTree(groupResult.getResponse().getContentAsString());
        long groupId = group.get("id").asLong();

        mockMvc.perform(apiPost("/v1/groups/join")
                        .header("Authorization", bearer(bob.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("inviteCode", group.get("inviteCode").asText()))))
                .andExpect(status().isOk());

        mockMvc.perform(apiPost("/v1/groups/" + groupId + "/expenses")
                        .header("Authorization", bearer(alice.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "description", "Debt for concurrent settlements",
                                "totalAmount", new BigDecimal("100.00"),
                                "splitType", "EXACT",
                                "category", "Shared",
                                "paidBy", bob.id(),
                                "splits", List.of(Map.of(
                                        "userId", alice.id(),
                                        "owedAmount", new BigDecimal("100.00")))))))
                .andExpect(status().isOk());

        String requestBody = json(Map.of(
                "payerId", alice.id(),
                "payeeId", bob.id(),
                "amount", new BigDecimal("30.00")));
        ExecutorService executor = Executors.newFixedThreadPool(10);
        CountDownLatch ready = new CountDownLatch(10);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<MvcResult>> attempts = new ArrayList<>();
            for (int attempt = 0; attempt < 10; attempt++) {
                attempts.add(executor.submit(() -> performConcurrentSettlement(
                        ready, start, groupId, alice.token(), requestBody)));
            }

            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<MvcResult> results = new ArrayList<>();
            for (Future<MvcResult> attempt : attempts) {
                results.add(attempt.get(30, TimeUnit.SECONDS));
            }

            assertThat(results.stream().filter(result -> result.getResponse().getStatus() == 200))
                    .hasSize(3);
            List<JsonNode> failures = results.stream()
                    .filter(result -> result.getResponse().getStatus() != 200)
                    .map(result -> {
                        try {
                            return objectMapper.readTree(result.getResponse().getContentAsString());
                        } catch (Exception exception) {
                            throw new IllegalStateException("Could not read settlement failure response", exception);
                        }
                    })
                    .toList();
            assertThat(failures).hasSize(7);
            assertThat(failures).allSatisfy(failure ->
                    assertThat(failure.get("code").asText())
                            .isIn("OVERPAYMENT", "NOTHING_OWED"));

            MvcResult settlementsResult = mockMvc.perform(
                            apiGet("/v1/groups/" + groupId + "/settlements", alice.token()))
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode settlements = objectMapper.readTree(settlementsResult.getResponse().getContentAsString())
                    .get("content");
            BigDecimal settledTotal = BigDecimal.ZERO;
            for (JsonNode settlement : settlements) {
                settledTotal = settledTotal.add(settlement.get("amount").decimalValue());
            }
            assertThat(settlements).hasSize(3);
            assertThat(settledTotal).isEqualByComparingTo("90.00");
            assertThat(settledTotal).isLessThanOrEqualTo(new BigDecimal("100.00"));
            assertBalance(groupId, alice.token(), alice.id(), "-10.00");
            assertBalance(groupId, alice.token(), bob.id(), "10.00");
        } finally {
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void expensePaginationSupportsFiltersSortingAndValidation() throws Exception {
        TestUser alice = register("Page User", uniqueEmail(), "password-alice");
        long groupId = createGroup(alice, "Pagination group");
        createExpenseForPagination(groupId, alice, "Coffee Shop", "Food", "10.00");
        createExpenseForPagination(groupId, alice, "Coffee beans", "Food", "20.00");
        createExpenseForPagination(groupId, alice, "Home rental", "Home", "30.00");
        createExpenseForPagination(groupId, alice, "Movie ticket", "Entertainment", "40.00");
        String base = "/v1/groups/" + groupId + "/expenses";

        assertPageCount(base + "?q=COFFEE", alice.token(), 2);
        assertPageCount(base + "?category=food", alice.token(), 2);
        assertPageCount(base + "?paidBy=" + alice.id(), alice.token(), 4);
        String today = LocalDate.now(ZoneOffset.UTC).toString();
        assertPageCount(base + "?from=" + today, alice.token(), 4);
        assertPageCount(base + "?to=" + today, alice.token(), 4);
        assertPageCount(base + "?minAmount=20", alice.token(), 3);
        assertPageCount(base + "?maxAmount=30", alice.token(), 3);
        assertPageCount(base + "?minAmount=20&maxAmount=30", alice.token(), 2);
        assertPageCount(base + "?q=coffee&category=Food&minAmount=20", alice.token(), 1);
        assertPageCount(base + "?q=%27%20OR%201%3D1%20--", alice.token(), 0);

        MvcResult sortedResult = mockMvc.perform(apiGet(base + "?sort=totalAmount,asc", alice.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].totalAmount").value(10.0))
                .andReturn();
        JsonNode sorted = objectMapper.readTree(sortedResult.getResponse().getContentAsString());
        assertThat(sorted.get("totalElements").asLong()).isEqualTo(4);
        mockMvc.perform(apiGet(base + "?sort=description,asc", alice.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].description").value("Coffee beans"));

        mockMvc.perform(apiGet(base + "?page=1&size=2", alice.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(2));
        mockMvc.perform(apiGet(base + "?page=2&size=2", alice.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0))
                .andExpect(jsonPath("$.totalPages").value(2));
        mockMvc.perform(apiGet(base + "?size=500", alice.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100))
                .andExpect(jsonPath("$.content.length()").value(4));

        mockMvc.perform(apiGet(base + "?page=-1", alice.token()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_QUERY_PARAM"));
        mockMvc.perform(apiGet(base + "?size=0", alice.token()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_QUERY_PARAM"));
        mockMvc.perform(apiGet(base + "?sort=id,desc", alice.token()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_QUERY_PARAM"));
        mockMvc.perform(apiGet(base + "?from=not-a-date", alice.token()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_QUERY_PARAM"));
        mockMvc.perform(apiGet(base + "?minAmount=30&maxAmount=20", alice.token()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_QUERY_PARAM"));
    }

    @Test
    void expensePageUsesBoundedSqlStatementsForTwentyExpensesAndFiveSplits() throws Exception {
        List<TestUser> users = new ArrayList<>();
        users.add(register("Page Owner", uniqueEmail(), "password-owner"));
        for (int i = 1; i < 5; i++) {
            users.add(register("Page Member " + i, uniqueEmail(), "password-member"));
        }

        MvcResult groupResult = mockMvc.perform(apiPost("/v1/groups")
                        .header("Authorization", bearer(users.get(0).token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Query count group"))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode group = objectMapper.readTree(groupResult.getResponse().getContentAsString());
        long groupId = group.get("id").asLong();
        String inviteCode = group.get("inviteCode").asText();
        for (int i = 1; i < users.size(); i++) {
            mockMvc.perform(apiPost("/v1/groups/join")
                            .header("Authorization", bearer(users.get(i).token()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("inviteCode", inviteCode))))
                    .andExpect(status().isOk());
        }

        List<Map<String, Long>> splits = users.stream()
                .map(user -> Map.of("userId", user.id()))
                .toList();
        for (int i = 0; i < 20; i++) {
            mockMvc.perform(apiPost("/v1/groups/" + groupId + "/expenses")
                            .header("Authorization", bearer(users.get(0).token()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of(
                                    "description", "Paged expense " + i,
                                    "totalAmount", new BigDecimal("50.00"),
                                    "splitType", "EQUAL",
                                    "category", "Food",
                                    "paidBy", users.get(0).id(),
                                    "splits", splits))))
                    .andExpect(status().isOk());
        }

        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        mockMvc.perform(apiGet("/v1/groups/" + groupId + "/expenses?page=0&size=20", users.get(0).token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(20))
                .andExpect(jsonPath("$.content[0].splits.length()").value(5));
        long statementCount = statistics.getPrepareStatementCount();
        System.out.println("Expense page of 20 with 5 splits per item SQL statements: " + statementCount);
        assertThat(statementCount).isLessThanOrEqualTo(8);
    }

    @Test
    void memberLifecycleRequiresSettledBalanceAndPreservesHistory() throws Exception {
        TestUser alice = register("Lifecycle Admin", uniqueEmail(), "password-alice");
        TestUser bob = register("Lifecycle Member", uniqueEmail(), "password-bob");
        long groupId = createGroup(alice, "Lifecycle group");
        joinGroup(groupId, alice.token(), bob);

        MvcResult expenseResult = mockMvc.perform(apiPost("/v1/groups/" + groupId + "/expenses")
                        .header("Authorization", bearer(alice.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "description", "Historical shared expense",
                                "totalAmount", new BigDecimal("10.00"),
                                "splitType", "EXACT",
                                "category", "Shared",
                                "paidBy", alice.id(),
                                "splits", List.of(Map.of(
                                        "userId", bob.id(),
                                        "owedAmount", new BigDecimal("10.00")))))))
                .andExpect(status().isOk())
                .andReturn();
        long expenseId = objectMapper.readTree(expenseResult.getResponse().getContentAsString())
                .get("id").asLong();

        mockMvc.perform(apiDelete("/v1/groups/" + groupId + "/members/me", bob.token()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BALANCE_NOT_SETTLED"));
        mockMvc.perform(apiDelete("/v1/groups/" + groupId + "/members/" + bob.id(), alice.token()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BALANCE_NOT_SETTLED"));

        mockMvc.perform(apiPost("/v1/groups/" + groupId + "/settlements")
                        .header("Authorization", bearer(bob.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "payerId", bob.id(),
                                "payeeId", alice.id(),
                                "amount", new BigDecimal("10.00")))))
                .andExpect(status().isOk());

        mockMvc.perform(apiDelete("/v1/groups/" + groupId + "/members/me", bob.token()))
                .andExpect(status().isNoContent());
        mockMvc.perform(apiGet("/v1/groups/" + groupId + "/expenses", alice.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(expenseId))
                .andExpect(jsonPath("$.content[0].splits[0].userName").value("Lifecycle Member"));
        long expenseVersion = objectMapper.readTree(expenseResult.getResponse().getContentAsString())
                .get("version").asLong();
        mockMvc.perform(apiPut("/v1/groups/" + groupId + "/expenses/" + expenseId)
                        .header("Authorization", bearer(alice.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "description", "Updated historical expense",
                                "totalAmount", new BigDecimal("10.00"),
                                "splitType", "EXACT",
                                "category", "Shared",
                                "paidBy", alice.id(),
                                "version", expenseVersion,
                                "splits", List.of(Map.of(
                                        "userId", bob.id(),
                                        "owedAmount", new BigDecimal("10.00")))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARTICIPANT"));
        mockMvc.perform(apiDelete("/v1/groups/" + groupId + "/members/me", alice.token()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_MEMBER"));
    }

    @Test
    void memberRoleAndAdminRulesAreEnforced() throws Exception {
        TestUser alice = register("Role Admin", uniqueEmail(), "password-alice");
        TestUser bob = register("Role Member", uniqueEmail(), "password-bob");
        long groupId = createGroup(alice, "Role group");
        joinGroup(groupId, alice.token(), bob);
        String memberPath = "/v1/groups/" + groupId + "/members/";

        mockMvc.perform(apiDelete(memberPath + alice.id(), bob.token()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_ALLOWED"));

        mockMvc.perform(apiDelete(memberPath + "me", alice.token()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_ADMIN"));

        mockMvc.perform(apiPut(memberPath + bob.id() + "/role")
                        .header("Authorization", bearer(alice.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("role", "ADMIN"))))
                .andExpect(status().isNoContent());
        mockMvc.perform(apiPut(memberPath + alice.id() + "/role")
                        .header("Authorization", bearer(alice.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("role", "MEMBER"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(apiPut(memberPath + bob.id() + "/role")
                        .header("Authorization", bearer(bob.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("role", "MEMBER"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_ADMIN"));
        mockMvc.perform(apiDelete(memberPath + bob.id(), bob.token()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_ADMIN"));

        mockMvc.perform(apiDelete(memberPath + alice.id(), bob.token()))
                .andExpect(status().isNoContent());
        mockMvc.perform(apiDelete(memberPath + "me", bob.token()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_MEMBER"));
    }

    @Test
    void concurrentLeaveAndExpenseCannotRacePastMembershipChecks() throws Exception {
        TestUser alice = register("Race Admin", uniqueEmail(), "password-alice");
        TestUser bob = register("Race Member", uniqueEmail(), "password-bob");
        long groupId = createGroup(alice, "Membership race group");
        joinGroup(groupId, alice.token(), bob);
        String body = json(Map.of(
                "description", "Expense during leave",
                "totalAmount", new BigDecimal("10.00"),
                "splitType", "EXACT",
                "category", "Shared",
                "paidBy", alice.id(),
                "splits", List.of(Map.of(
                        "userId", bob.id(),
                        "owedAmount", new BigDecimal("10.00")))));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<MvcResult> leave = executor.submit(() ->
                    performConcurrentLeave(ready, start, groupId, bob.token()));
            Future<MvcResult> expense = executor.submit(() ->
                    performConcurrentNewExpense(ready, start, groupId, alice.token(), body));
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            MvcResult leaveResult = leave.get(20, TimeUnit.SECONDS);
            MvcResult expenseResult = expense.get(20, TimeUnit.SECONDS);
            int leaveStatus = leaveResult.getResponse().getStatus();
            int expenseStatus = expenseResult.getResponse().getStatus();
            assertThat(List.of(leaveStatus, expenseStatus)).containsAnyOf(204, 200);
            assertThat(leaveStatus == 204 && expenseStatus == 200).isFalse();
            if (leaveStatus == 204) {
                assertThat(expenseStatus).isEqualTo(400);
                assertThat(objectMapper.readTree(expenseResult.getResponse().getContentAsString())
                        .get("code").asText()).isEqualTo("INVALID_PARTICIPANT");
            } else {
                assertThat(leaveStatus).isEqualTo(409);
                assertThat(objectMapper.readTree(leaveResult.getResponse().getContentAsString())
                        .get("code").asText()).isEqualTo("BALANCE_NOT_SETTLED");
                assertThat(expenseStatus).isEqualTo(200);
            }
        } finally {
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void activityFeedRecordsEveryBusinessEventAndRollsBackAtomically() throws Exception {
        TestUser alice = register("Activity Admin", uniqueEmail(), "password-alice");
        TestUser bob = register("Activity Member", uniqueEmail(), "password-bob");
        TestUser carol = register("Activity Leaver", uniqueEmail(), "password-carol");
        long groupId = createGroup(alice, "Activity group");
        assertThat(activityLogRepository.countByGroup_IdAndType(groupId, ActivityType.MEMBER_JOINED)).isEqualTo(1);
        joinGroup(groupId, alice.token(), bob);
        joinGroup(groupId, alice.token(), carol);
        assertThat(activityLogRepository.countByGroup_IdAndType(groupId, ActivityType.MEMBER_JOINED)).isEqualTo(3);

        MvcResult firstExpense = createExpenseForPagination(
                groupId, alice, "Self expense", "Shared", "10.00");
        long firstExpenseId = objectMapper.readTree(firstExpense.getResponse().getContentAsString())
                .get("id").asLong();
        long firstVersion = objectMapper.readTree(firstExpense.getResponse().getContentAsString())
                .get("version").asLong();
        assertThat(activityLogRepository.countByGroup_IdAndType(groupId, ActivityType.EXPENSE_CREATED)).isEqualTo(1);
        mockMvc.perform(apiPut("/v1/groups/" + groupId + "/expenses/" + firstExpenseId)
                        .header("Authorization", bearer(alice.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "description", "Edited self expense",
                                "totalAmount", new BigDecimal("10.00"),
                                "splitType", "EXACT",
                                "category", "Shared",
                                "paidBy", alice.id(),
                                "version", firstVersion,
                                "splits", List.of(Map.of(
                                        "userId", alice.id(),
                                        "owedAmount", new BigDecimal("10.00")))))))
                .andExpect(status().isOk());
        assertThat(activityLogRepository.countByGroup_IdAndType(groupId, ActivityType.EXPENSE_EDITED)).isEqualTo(1);

        MvcResult disposable = createExpenseForPagination(
                groupId, alice, "Disposable", "Shared", "5.00");
        long disposableId = objectMapper.readTree(disposable.getResponse().getContentAsString())
                .get("id").asLong();
        mockMvc.perform(apiDelete("/v1/groups/" + groupId + "/expenses/" + disposableId, alice.token()))
                .andExpect(status().isNoContent());
        assertThat(activityLogRepository.countByGroup_IdAndType(groupId, ActivityType.EXPENSE_DELETED)).isEqualTo(1);
        assertThat(activityLogRepository.countByGroup_IdAndType(groupId, ActivityType.EXPENSE_CREATED)).isEqualTo(2);

        MvcResult debt = mockMvc.perform(apiPost("/v1/groups/" + groupId + "/expenses")
                        .header("Authorization", bearer(alice.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "description", "Debt before settlement",
                                "totalAmount", new BigDecimal("12.00"),
                                "splitType", "EXACT",
                                "category", "Shared",
                                "paidBy", alice.id(),
                                "splits", List.of(Map.of(
                                        "userId", bob.id(),
                                        "owedAmount", new BigDecimal("12.00")))))))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(debt).isNotNull();
        assertThat(activityLogRepository.countByGroup_IdAndType(groupId, ActivityType.EXPENSE_CREATED)).isEqualTo(3);
        mockMvc.perform(apiPost("/v1/groups/" + groupId + "/settlements")
                        .header("Authorization", bearer(bob.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "payerId", bob.id(),
                                "payeeId", alice.id(),
                                "amount", new BigDecimal("12.00")))))
                .andExpect(status().isOk());
        assertThat(activityLogRepository.countByGroup_IdAndType(groupId, ActivityType.SETTLEMENT_CREATED)).isEqualTo(1);

        mockMvc.perform(apiPut("/v1/groups/" + groupId + "/members/" + bob.id() + "/role")
                        .header("Authorization", bearer(alice.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("role", "ADMIN"))))
                .andExpect(status().isNoContent());
        assertThat(activityLogRepository.countByGroup_IdAndType(groupId, ActivityType.MEMBER_ROLE_CHANGED)).isEqualTo(1);
        mockMvc.perform(apiDelete("/v1/groups/" + groupId + "/members/" + bob.id(), alice.token()))
                .andExpect(status().isNoContent());
        assertThat(activityLogRepository.countByGroup_IdAndType(groupId, ActivityType.MEMBER_REMOVED)).isEqualTo(1);
        mockMvc.perform(apiDelete("/v1/groups/" + groupId + "/members/me", carol.token()))
                .andExpect(status().isNoContent());
        assertThat(activityLogRepository.countByGroup_IdAndType(groupId, ActivityType.MEMBER_LEFT)).isEqualTo(1);

        long eventCount = activityLogRepository.countByGroup_Id(groupId);
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            activityLogService.record(groupId, alice.id(), ActivityType.EXPENSE_CREATED,
                    "EXPENSE", 999L, "Expense created");
            throw new IllegalStateException("roll back test operation");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(activityLogRepository.countByGroup_Id(groupId)).isEqualTo(eventCount);

        mockMvc.perform(apiGet("/v1/groups/" + groupId + "/activity?page=0&size=100", alice.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value((int) eventCount))
                .andExpect(jsonPath("$.content[0].type").value("MEMBER_LEFT"))
                .andExpect(jsonPath("$.content[0].actor.email").doesNotExist());
        assertThat(activityLogRepository.findByGroup_IdOrderByCreatedAtDescIdDesc(groupId,
                org.springframework.data.domain.PageRequest.of(0, 100)).getContent()).allSatisfy(activity ->
                assertThat(activity.getSummary()).doesNotContain("@"));
    }

    @Test
    void csvExportAppliesFiltersEscapesCellsAndKeepsUnicodeNames() throws Exception {
        TestUser alice = register("München Owner", uniqueEmail(), "password-alice");
        TestUser bob = register("李雪", uniqueEmail(), "password-bob");
        long groupId = createGroup(alice, "Café Crew");
        joinGroup(groupId, alice.token(), bob);
        mockMvc.perform(apiPost("/v1/groups/" + groupId + "/expenses")
                        .header("Authorization", bearer(alice.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "description", "Lunch, \"team\"\nsecond line",
                                "totalAmount", new BigDecimal("12.00"),
                                "splitType", "EXACT",
                                "category", "Food",
                                "paidBy", alice.id(),
                                "splits", List.of(
                                        Map.of("userId", alice.id(), "owedAmount", new BigDecimal("6.00")),
                                        Map.of("userId", bob.id(), "owedAmount", new BigDecimal("6.00")))))))
                .andExpect(status().isOk());
        mockMvc.perform(apiPost("/v1/groups/" + groupId + "/expenses")
                        .header("Authorization", bearer(alice.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "description", "=1+1",
                                "totalAmount", new BigDecimal("7.00"),
                                "splitType", "EQUAL",
                                "category", "Travel",
                                "paidBy", alice.id(),
                                "splits", List.of(Map.of("userId", alice.id()))))))
                .andExpect(status().isOk());

        MvcResult filtered = performCsvExport(
                "/v1/groups/" + groupId + "/expenses/export.csv?category=Food&minAmount=12&maxAmount=12",
                alice.token());
        assertThat(filtered.getResponse().getContentType()).contains("text/csv", "UTF-8");
        assertThat(filtered.getResponse().getHeader("Content-Disposition"))
                .contains("cafe-crew-expenses.csv");
        String filteredCsv = filtered.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(filteredCsv).contains("李雪");
        assertThat(filteredCsv).contains("\"Lunch, \"\"team\"\"\nsecond line\"");
        assertThat(filteredCsv).doesNotContain("=1+1");

        String allCsv = performCsvExport(
                "/v1/groups/" + groupId + "/expenses/export.csv", alice.token())
                .getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(allCsv).contains(",'=1+1,Travel,");
    }

    private MvcResult performCsvExport(String path, String token) throws Exception {
        MvcResult result = mockMvc.perform(apiGet(path, token))
                .andExpect(status().isOk())
                .andReturn();
        return result.getRequest().isAsyncStarted()
                ? mockMvc.perform(asyncDispatch(result)).andReturn()
                : result;
    }

    @Test
    void expenseIdempotencyReplaysResponseAndRejectsChangedBody() throws Exception {
        TestUser alice = register("Idempotent User", uniqueEmail(), "password-alice");
        long groupId = createGroup(alice, "Idempotency group");
        String key = UUID.randomUUID().toString();
        String endpoint = "/v1/groups/" + groupId + "/expenses";
        String firstBody = """
                {"description":"Idempotent lunch","totalAmount":10.00,"splitType":"EQUAL","category":"Food","paidBy":%d,"splits":[{"userId":%d}]}
                """.formatted(alice.id(), alice.id());
        String normalizedEquivalentBody = """
                {"splits":[{"userId":%d}],"paidBy":%d,"category":"Food","splitType":"EQUAL","totalAmount":10.0,"description":"Idempotent lunch"}
                """.formatted(alice.id(), alice.id());

        MvcResult first = mockMvc.perform(apiPost(endpoint)
                        .header("Authorization", bearer(alice.token()))
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstBody))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult replay = mockMvc.perform(apiPost(endpoint)
                        .header("Authorization", bearer(alice.token()))
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(normalizedEquivalentBody))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(objectMapper.readTree(replay.getResponse().getContentAsString()))
                .isEqualTo(objectMapper.readTree(first.getResponse().getContentAsString()));
        assertThat(expenseRepository.findWithSplitsByGroupId(groupId)).hasSize(1);
        assertThat(idempotencyRepository.countByUserIdAndEndpoint(alice.id(), endpoint)).isEqualTo(1);

        mockMvc.perform(apiPost(endpoint)
                        .header("Authorization", bearer(alice.token()))
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstBody.replace("Idempotent lunch", "Changed lunch")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
        assertThat(expenseRepository.findWithSplitsByGroupId(groupId)).hasSize(1);
    }

    @Test
    void fiveParallelExpenseRequestsWithTheSameKeyCreateOneExpense() throws Exception {
        TestUser alice = register("Parallel Idempotent User", uniqueEmail(), "password-alice");
        long groupId = createGroup(alice, "Parallel idempotency group");
        String endpoint = "/v1/groups/" + groupId + "/expenses";
        String key = UUID.randomUUID().toString();
        String body = json(Map.of(
                "description", "One expense",
                "totalAmount", new BigDecimal("25.00"),
                "splitType", "EQUAL",
                "category", "Food",
                "paidBy", alice.id(),
                "splits", List.of(Map.of("userId", alice.id()))));

        ExecutorService executor = Executors.newFixedThreadPool(5);
        CountDownLatch ready = new CountDownLatch(5);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<MvcResult>> attempts = new ArrayList<>();
            for (int attempt = 0; attempt < 5; attempt++) {
                attempts.add(executor.submit(() -> performConcurrentExpense(
                        ready, start, groupId, alice.token(), key, body)));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<MvcResult> results = new ArrayList<>();
            for (Future<MvcResult> attempt : attempts) {
                results.add(attempt.get(30, TimeUnit.SECONDS));
            }

            assertThat(results).allSatisfy(result ->
                    assertThat(result.getResponse().getStatus()).isEqualTo(200));
            JsonNode expectedBody = objectMapper.readTree(results.get(0).getResponse().getContentAsString());
            assertThat(results).allSatisfy(result -> {
                try {
                    assertThat(objectMapper.readTree(result.getResponse().getContentAsString()))
                            .isEqualTo(expectedBody);
                } catch (Exception exception) {
                    throw new IllegalStateException("Could not read idempotent expense response", exception);
                }
            });
            assertThat(expenseRepository.findWithSplitsByGroupId(groupId)).hasSize(1);
            assertThat(idempotencyRepository.countByUserIdAndEndpoint(alice.id(), endpoint)).isEqualTo(1);
        } finally {
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void settlementIdempotencyReplaysWithoutApplyingSettlementTwice() throws Exception {
        TestUser alice = register("Settlement Idempotency Payer", uniqueEmail(), "password-alice");
        TestUser bob = register("Settlement Idempotency Payee", uniqueEmail(), "password-bob");
        MvcResult groupResult = mockMvc.perform(apiPost("/v1/groups")
                        .header("Authorization", bearer(alice.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Idempotent settlement group"))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode group = objectMapper.readTree(groupResult.getResponse().getContentAsString());
        long groupId = group.get("id").asLong();
        mockMvc.perform(apiPost("/v1/groups/join")
                        .header("Authorization", bearer(bob.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("inviteCode", group.get("inviteCode").asText()))))
                .andExpect(status().isOk());
        mockMvc.perform(apiPost("/v1/groups/" + groupId + "/expenses")
                        .header("Authorization", bearer(alice.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "description", "Settlement debt",
                                "totalAmount", new BigDecimal("20.00"),
                                "splitType", "EXACT",
                                "category", "Shared",
                                "paidBy", bob.id(),
                                "splits", List.of(Map.of(
                                        "userId", alice.id(),
                                        "owedAmount", new BigDecimal("20.00")))))))
                .andExpect(status().isOk());

        String endpoint = "/v1/groups/" + groupId + "/settlements";
        String key = UUID.randomUUID().toString();
        String body = json(Map.of(
                "payerId", alice.id(),
                "payeeId", bob.id(),
                "amount", new BigDecimal("20.00")));
        MvcResult first = mockMvc.perform(apiPost(endpoint)
                        .header("Authorization", bearer(alice.token()))
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult replay = mockMvc.perform(apiPost(endpoint)
                        .header("Authorization", bearer(alice.token()))
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(objectMapper.readTree(replay.getResponse().getContentAsString()))
                .isEqualTo(objectMapper.readTree(first.getResponse().getContentAsString()));
        MvcResult settlements = mockMvc.perform(apiGet(endpoint, alice.token()))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(settlements.getResponse().getContentAsString())
                .get("content")).hasSize(1);
        assertThat(idempotencyRepository.countByUserIdAndEndpoint(alice.id(), endpoint)).isEqualTo(1);
    }

    @Test
    void requestsWithoutIdempotencyKeyContinueToCreateNormally() throws Exception {
        TestUser alice = register("No Key User", uniqueEmail(), "password-alice");
        long groupId = createGroup(alice, "No key group");
        String endpoint = "/v1/groups/" + groupId + "/expenses";
        String body = json(Map.of(
                "description", "Unkeyed expense",
                "totalAmount", new BigDecimal("10.00"),
                "splitType", "EQUAL",
                "category", "Food",
                "paidBy", alice.id(),
                "splits", List.of(Map.of("userId", alice.id()))));

        for (int attempt = 0; attempt < 2; attempt++) {
            mockMvc.perform(apiPost(endpoint)
                            .header("Authorization", bearer(alice.token()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isOk());
        }
        assertThat(expenseRepository.findWithSplitsByGroupId(groupId)).hasSize(2);
        assertThat(idempotencyRepository.countByUserIdAndEndpoint(alice.id(), endpoint)).isZero();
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
        mockMvc.perform(apiGet("/v1/groups/" + groupId + "/activity", bob.token()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_MEMBER"));
        mockMvc.perform(apiGet("/v1/groups/" + groupId + "/expenses/export.csv", bob.token()))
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

    @Test
    void loginSetsRefreshCookieAndRefreshRotatesWithinGraceWindow() throws Exception {
        String email = uniqueEmail();
        register("Cookie User", email, "valid-password");
        MvcResult login = mockMvc.perform(apiPost("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", "valid-password"))))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(login.getResponse().getHeader("Set-Cookie"))
                .contains("splitease_refresh_token=", "HttpOnly", "Path=/api/auth",
                        "SameSite=Lax", "Max-Age=604800", "Secure");
        String first = refreshCookieValue(login);
        assertThat(refreshTokenRepository.findByTokenHash(RefreshTokenService.hashToken(first))).isPresent();

        MvcResult refreshed = mockMvc.perform(refreshRequest(first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").exists())
                .andReturn();
        String second = refreshCookieValue(refreshed);
        assertThat(second).isNotEqualTo(first);

        mockMvc.perform(refreshRequest(first))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REFRESH_IN_PROGRESS"));
        mockMvc.perform(refreshRequest(second))
                .andExpect(status().isOk());
    }

    @Test
    void reusedRotatedTokenAfterGraceWindowRevokesWholeFamily() throws Exception {
        String email = uniqueEmail();
        register("Reuse User", email, "valid-password");
        String first = refreshCookieValue(loginRequest(email, "valid-password"));
        String second = refreshCookieValue(mockMvc.perform(refreshRequest(first))
                .andExpect(status().isOk()).andReturn());

        RefreshToken rotated = refreshTokenRepository
                .findByTokenHash(RefreshTokenService.hashToken(first)).orElseThrow();
        rotated.setRevokedAt(Instant.now().minusSeconds(60));
        refreshTokenRepository.save(rotated);

        mockMvc.perform(refreshRequest(first))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_REUSE_DETECTED"));
        mockMvc.perform(refreshRequest(second))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_REUSE_DETECTED"));
    }

    @Test
    void expiredRefreshTokenIsRejected() throws Exception {
        String email = uniqueEmail();
        register("Expired User", email, "valid-password");
        String cookie = refreshCookieValue(loginRequest(email, "valid-password"));
        RefreshToken token = refreshTokenRepository
                .findByTokenHash(RefreshTokenService.hashToken(cookie)).orElseThrow();
        token.setExpiresAt(Instant.now().minusSeconds(5));
        refreshTokenRepository.save(token);

        mockMvc.perform(refreshRequest(cookie))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REFRESH_TOKEN_EXPIRED"));
    }

    @Test
    void logoutRevokesFamilyAndClearsCookie() throws Exception {
        String email = uniqueEmail();
        register("Logout User", email, "valid-password");
        String cookie = refreshCookieValue(loginRequest(email, "valid-password"));

        MvcResult logout = mockMvc.perform(apiPost("/auth/logout")
                        .cookie(new jakarta.servlet.http.Cookie("splitease_refresh_token", cookie))
                        .header("X-Requested-With", "splitease")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNoContent())
                .andReturn();
        assertThat(logout.getResponse().getHeader("Set-Cookie")).contains("Max-Age=0");

        mockMvc.perform(refreshRequest(cookie))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_REUSE_DETECTED"));
    }

    @Test
    void logoutAllRevokesEveryFamily() throws Exception {
        String email = uniqueEmail();
        register("Logout All User", email, "valid-password");
        String firstCookie = refreshCookieValue(loginRequest(email, "valid-password"));
        MvcResult secondLogin = loginRequest(email, "valid-password");
        String secondCookie = refreshCookieValue(secondLogin);
        String accessToken = objectMapper.readTree(secondLogin.getResponse().getContentAsString())
                .get("token").asText();

        mockMvc.perform(apiPost("/auth/logout-all")
                        .header("Authorization", bearer(accessToken)))
                .andExpect(status().isNoContent());
        mockMvc.perform(refreshRequest(firstCookie)).andExpect(status().isUnauthorized());
        mockMvc.perform(refreshRequest(secondCookie)).andExpect(status().isUnauthorized());
    }

    @Test
    void changePasswordValidatesRulesAndRevokesAllSessions() throws Exception {
        TestUser user = register("Password User", uniqueEmail(), "valid-password");
        String cookie = refreshCookieValue(loginRequest(user.email(), "valid-password"));

        mockMvc.perform(apiPost("/auth/change-password")
                        .header("Authorization", bearer(user.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("currentPassword", "wrong-password",
                                "newPassword", "brand-new-password-1"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("CURRENT_PASSWORD_INCORRECT"));
        mockMvc.perform(apiPost("/auth/change-password")
                        .header("Authorization", bearer(user.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("currentPassword", "valid-password",
                                "newPassword", "short1234"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PASSWORD_TOO_SHORT"));
        mockMvc.perform(apiPost("/auth/change-password")
                        .header("Authorization", bearer(user.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("currentPassword", "valid-password",
                                "newPassword", "valid-password"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PASSWORD_REUSED"));
        mockMvc.perform(apiPost("/auth/change-password")
                        .header("Authorization", bearer(user.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("currentPassword", "valid-password",
                                "newPassword", user.email()))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PASSWORD_EQUALS_EMAIL"));

        mockMvc.perform(apiPost("/auth/change-password")
                        .header("Authorization", bearer(user.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("currentPassword", "valid-password",
                                "newPassword", "brand-new-password-1"))))
                .andExpect(status().isNoContent());
        mockMvc.perform(refreshRequest(cookie)).andExpect(status().isUnauthorized());
        mockMvc.perform(apiPost("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", user.email(), "password", "valid-password"))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(apiPost("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", user.email(), "password", "brand-new-password-1"))))
                .andExpect(status().isOk());
    }

    @Test
    void csrfHeaderAndJsonContentTypeAreRequiredForCookieEndpoints() throws Exception {
        String email = uniqueEmail();
        register("Csrf User", email, "valid-password");
        String cookie = refreshCookieValue(loginRequest(email, "valid-password"));

        mockMvc.perform(apiPost("/auth/refresh")
                        .cookie(new jakarta.servlet.http.Cookie("splitease_refresh_token", cookie))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_CHECK_FAILED"));
        mockMvc.perform(apiPost("/auth/refresh")
                        .cookie(new jakarta.servlet.http.Cookie("splitease_refresh_token", cookie))
                        .header("X-Requested-With", "splitease")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_CHECK_FAILED"));
        mockMvc.perform(apiPost("/auth/logout")
                        .cookie(new jakarta.servlet.http.Cookie("splitease_refresh_token", cookie))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_CHECK_FAILED"));
        mockMvc.perform(refreshRequest(cookie)).andExpect(status().isOk());
    }

    @Test
    void securityHeadersArePresentOnAuthResponses() throws Exception {
        mockMvc.perform(apiGet("/auth/me", null))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(header().string("Content-Security-Policy", containsString("default-src 'none'")));
        mockMvc.perform(apiGet("/auth/me", null).secure(true))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Strict-Transport-Security", containsString("max-age=31536000")));
    }

    @Test
    void refreshRateLimitReturns429AfterThirtyFailures() throws Exception {
        for (int attempt = 0; attempt < 30; attempt++) {
            mockMvc.perform(refreshRequest("invalid-token").with(request -> {
                    request.setRemoteAddr("203.0.113.77");
                    return request;
                }))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(refreshRequest("invalid-token").with(request -> {
                    request.setRemoteAddr("203.0.113.77");
                    return request;
                }))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("TOO_MANY_ATTEMPTS"));
    }

    @Test
    void parallelRefreshWithSameCookieProducesOnlyOneSuccessor() throws Exception {
        String email = uniqueEmail();
        register("Parallel Refresh User", email, "valid-password");
        String cookie = refreshCookieValue(loginRequest(email, "valid-password"));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<MvcResult> first = executor.submit(() -> {
                ready.countDown();
                start.await();
                return mockMvc.perform(refreshRequest(cookie)).andReturn();
            });
            Future<MvcResult> second = executor.submit(() -> {
                ready.countDown();
                start.await();
                return mockMvc.perform(refreshRequest(cookie)).andReturn();
            });
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            MvcResult firstResult = first.get(30, TimeUnit.SECONDS);
            MvcResult secondResult = second.get(30, TimeUnit.SECONDS);
            List<Integer> statuses = List.of(
                    firstResult.getResponse().getStatus(), secondResult.getResponse().getStatus());
            assertThat(statuses).containsExactlyInAnyOrder(200, 409);

            MvcResult winner = firstResult.getResponse().getStatus() == 200 ? firstResult : secondResult;
            mockMvc.perform(refreshRequest(refreshCookieValue(winner)))
                    .andExpect(status().isOk());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void registerRejectsPasswordShorterThanTenCharacters() throws Exception {
        mockMvc.perform(apiPost("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Short Password",
                                "email", uniqueEmail(), "password", "short123"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.validationErrors.password", containsString("10")));
    }

    private MvcResult loginRequest(String email, String password) throws Exception {
        return mockMvc.perform(apiPost("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
    }

    private MockHttpServletRequestBuilder refreshRequest(String rawCookie) {
        return apiPost("/auth/refresh")
                .cookie(new jakarta.servlet.http.Cookie("splitease_refresh_token", rawCookie))
                .header("X-Requested-With", "splitease")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}");
    }

    private String refreshCookieValue(MvcResult result) {
        jakarta.servlet.http.Cookie cookie = result.getResponse().getCookie("splitease_refresh_token");
        assertThat(cookie).isNotNull();
        return cookie.getValue();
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

    private MvcResult createExpenseForPagination(
            long groupId,
            TestUser user,
            String description,
            String category,
            String amount) throws Exception {
        return mockMvc.perform(apiPost("/v1/groups/" + groupId + "/expenses")
                        .header("Authorization", bearer(user.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "description", description,
                                "totalAmount", new BigDecimal(amount),
                                "splitType", "EQUAL",
                                "category", category,
                                "paidBy", user.id(),
                                "splits", List.of(Map.of("userId", user.id()))))))
                .andExpect(status().isOk())
                .andReturn();
    }

    private void assertPageCount(String path, String token, long expectedCount) throws Exception {
        mockMvc.perform(apiGet(path, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(expectedCount));
    }

    private void joinGroup(long groupId, String ownerToken, TestUser member) throws Exception {
        MvcResult groupResult = mockMvc.perform(apiGet("/v1/groups/" + groupId, ownerToken))
                .andExpect(status().isOk())
                .andReturn();
        String inviteCode = objectMapper.readTree(groupResult.getResponse().getContentAsString())
                .get("inviteCode").asText();
        mockMvc.perform(apiPost("/v1/groups/join")
                        .header("Authorization", bearer(member.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("inviteCode", inviteCode))))
                .andExpect(status().isOk());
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

    private long createGroup(TestUser user, String name) throws Exception {
        MvcResult result = mockMvc.perform(apiPost("/v1/groups")
                        .header("Authorization", bearer(user.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", name))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private MvcResult performConcurrentEdit(
            CountDownLatch ready,
            CountDownLatch start,
            long groupId,
            long expenseId,
            String token,
            String requestBody) throws Exception {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting to start concurrent expense edit");
        }
        return mockMvc.perform(apiPut("/v1/groups/" + groupId + "/expenses/" + expenseId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();
    }

    private MvcResult performConcurrentSettlement(
            CountDownLatch ready,
            CountDownLatch start,
            long groupId,
            String token,
            String requestBody) throws Exception {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting to start concurrent settlement");
        }
        return mockMvc.perform(apiPost("/v1/groups/" + groupId + "/settlements")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();
    }

    private MvcResult performConcurrentLeave(
            CountDownLatch ready,
            CountDownLatch start,
            long groupId,
            String token) throws Exception {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting to start concurrent member leave");
        }
        return mockMvc.perform(apiDelete("/v1/groups/" + groupId + "/members/me", token))
                .andReturn();
    }

    private MvcResult performConcurrentNewExpense(
            CountDownLatch ready,
            CountDownLatch start,
            long groupId,
            String token,
            String requestBody) throws Exception {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting to start concurrent expense creation");
        }
        return mockMvc.perform(apiPost("/v1/groups/" + groupId + "/expenses")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();
    }

    private MvcResult performConcurrentExpense(
            CountDownLatch ready,
            CountDownLatch start,
            long groupId,
            String token,
            String idempotencyKey,
            String requestBody) throws Exception {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting to start concurrent expense");
        }
        return mockMvc.perform(apiPost("/v1/groups/" + groupId + "/expenses")
                        .header("Authorization", bearer(token))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();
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

    private static MockHttpServletRequestBuilder apiPut(String path) {
        return put("/api" + path).contextPath("/api").servletPath(path);
    }

    private static MockHttpServletRequestBuilder apiDelete(String path, String token) {
        return delete("/api" + path).contextPath("/api").servletPath(path)
                .header("Authorization", bearer(token));
    }

    private static MockHttpServletRequestBuilder apiGet(String path, String token) {
        String servletPath = path.split("\\?", 2)[0];
        MockHttpServletRequestBuilder request = get("/api" + path)
                .contextPath("/api")
                .servletPath(servletPath);
        return token == null ? request : request.header("Authorization", bearer(token));
    }

    private record TestUser(long id, String email, String token) {
    }
}
