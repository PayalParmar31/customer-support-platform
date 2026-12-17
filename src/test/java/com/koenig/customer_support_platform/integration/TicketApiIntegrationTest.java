package com.koenig.customer_support_platform.integration;

import com.koenig.customer_support_platform.dto.CreateTicketRequest;
import com.koenig.customer_support_platform.dto.ErrorDetail;
import com.koenig.customer_support_platform.dto.TicketResponse;
import com.koenig.customer_support_platform.dto.UpdateTicketRequest;
import com.koenig.customer_support_platform.entity.Ticket;
import com.koenig.customer_support_platform.entity.TicketCategory;
import com.koenig.customer_support_platform.entity.TicketPriority;
import com.koenig.customer_support_platform.entity.TicketStatus;
import com.koenig.customer_support_platform.repository.TicketRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(
    properties = {
        "spring.ai.mcp.server.enabled=false",
        "spring.autoconfigure.exclude=org.springframework.ai.mcp.server.webmvc.autoconfigure.McpServerStreamableHttpWebMvcAutoConfiguration,org.springframework.ai.mcp.server.common.autoconfigure.McpServerJsonMapperAutoConfiguration,org.springframework.ai.mcp.server.common.autoconfigure.annotations.McpServerSpecificationFactoryAutoConfiguration"
    }
)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Ticket API Integration Tests")
class TicketApiIntegrationTest {

    @DynamicPropertySource
    static void disableMcp(DynamicPropertyRegistry registry) {
        registry.add("spring.ai.mcp.server.enabled", () -> "false");
        registry.add("spring.autoconfigure.exclude", () ->
            "org.springframework.ai.mcp.server.webmvc.autoconfigure.McpServerStreamableHttpWebMvcAutoConfiguration," +
            "org.springframework.ai.mcp.server.common.autoconfigure.McpServerJsonMapperAutoConfiguration," +
            "org.springframework.ai.mcp.server.common.autoconfigure.annotations.McpServerSpecificationFactoryAutoConfiguration");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private ObjectMapper objectMapper;

    private UUID billingHighId;
    private UUID technicalUrgentId;
    private UUID accountLowId;

    @BeforeEach
    void setUp() throws Exception {
        // Clean up all existing tickets
        ticketRepository.findAll().forEach(t -> ticketRepository.deleteById(t.getId()));

        // Seed three tickets via POST /tickets
        billingHighId = createTicketAndGetId("Alice Billing", "alice@example.com", "Billing issue", "Need refund", TicketCategory.BILLING, TicketPriority.HIGH);
        technicalUrgentId = createTicketAndGetId("Bob Technical", "bob@example.com", "Server down", "Production outage", TicketCategory.TECHNICAL, TicketPriority.URGENT);
        accountLowId = createTicketAndGetId("Carol Account", "carol@example.com", "Password reset", "Forgot password", TicketCategory.ACCOUNT, TicketPriority.LOW);
    }

    private UUID createTicketAndGetId(String customerName, String customerEmail, String subject, String description,
                                       TicketCategory category, TicketPriority priority) throws Exception {
        CreateTicketRequest request = new CreateTicketRequest();
        request.setCustomerName(customerName);
        request.setCustomerEmail(customerEmail);
        request.setSubject(subject);
        request.setDescription(description);
        request.setCategory(category);
        request.setPriority(priority);

        MvcResult result = mockMvc.perform(post("/tickets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(request)))
                .andExpect(status().isCreated())
                .andReturn();

        String response = result.getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(response).get("data").get("id").asText());
    }

    private String toJson(Object obj) throws Exception {
        return objectMapper.registerModule(new JavaTimeModule()).writeValueAsString(obj);
    }

    private void assertErrorResponse(MvcResult result, int expectedStatus, String expectedCode) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(expectedStatus);
        String response = result.getResponse().getContentAsString();
        assertThat(response).contains("\"success\":false");
        assertThat(response).contains("\"code\":\"" + expectedCode + "\"");
        assertThat(response).contains("\"message\"");
        // Jackson error messages include "at [Source: ...]" for JSON location - this is NOT a stack trace
        // Only reject actual Java stack traces (e.g., "at com.", "at org.", "at java.")
        assertThat(response).doesNotContain("stack");
        assertThat(response).doesNotMatch(".*\\bat\\s+\\w+\\..*");
    }

    @Nested
    @DisplayName("POST /tickets")
    class CreateTicketTests {

        @Test
        @DisplayName("should return 201 with generated id, createdAt, updatedAt and default status")
        void shouldReturn201WithGeneratedFieldsAndDefaultStatus() throws Exception {
            // Arrange
            CreateTicketRequest request = new CreateTicketRequest();
            request.setCustomerName("Test User");
            request.setCustomerEmail("test@example.com");
            request.setSubject("Test Subject");
            request.setDescription("Test Description");
            request.setCategory(TicketCategory.TECHNICAL);
            request.setPriority(TicketPriority.HIGH);
            // category and priority are required by validation; status defaults to OPEN

            // Act & Assert
            mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.error").doesNotExist())
                    .andExpect(jsonPath("$.data.id").exists())
                    .andExpect(jsonPath("$.data.createdAt").exists())
                    .andExpect(jsonPath("$.data.updatedAt").exists())
                    .andExpect(jsonPath("$.data.status").value("OPEN"))
                    .andExpect(jsonPath("$.data.category").value("TECHNICAL"))
                    .andExpect(jsonPath("$.data.priority").value("HIGH"))
                    .andExpect(jsonPath("$.data.customerName").value("Test User"))
                    .andExpect(jsonPath("$.data.customerEmail").value("test@example.com"))
                    .andExpect(jsonPath("$.data.subject").value("Test Subject"))
                    .andExpect(jsonPath("$.data.description").value("Test Description"));
        }

        @Test
        @DisplayName("should return 400 VALIDATION_ERROR for missing customerName")
        void shouldReturn400ValidationErrorForMissingCustomerName() throws Exception {
            CreateTicketRequest request = new CreateTicketRequest();
            request.setCustomerName("");
            request.setCustomerEmail("test@example.com");
            request.setSubject("Test Subject");
            request.setDescription("Test Description");
            request.setCategory(TicketCategory.TECHNICAL);
            request.setPriority(TicketPriority.HIGH);

            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "VALIDATION_ERROR");
            String response = result.getResponse().getContentAsString();
            assertThat(response).contains("customerName");
        }

        @Test
        @DisplayName("should return 400 VALIDATION_ERROR for invalid email")
        void shouldReturn400ValidationErrorForInvalidEmail() throws Exception {
            CreateTicketRequest request = new CreateTicketRequest();
            request.setCustomerName("Test User");
            request.setCustomerEmail("not-an-email");
            request.setSubject("Test Subject");
            request.setDescription("Test Description");
            request.setCategory(TicketCategory.TECHNICAL);
            request.setPriority(TicketPriority.HIGH);

            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "VALIDATION_ERROR");
            String response = result.getResponse().getContentAsString();
            assertThat(response).contains("customerEmail");
        }

        @Test
        @DisplayName("should return 400 VALIDATION_ERROR for subject over 200 chars")
        void shouldReturn400ValidationErrorForSubjectOver200Chars() throws Exception {
            CreateTicketRequest request = new CreateTicketRequest();
            request.setCustomerName("Test User");
            request.setCustomerEmail("test@example.com");
            request.setSubject("a".repeat(201));
            request.setDescription("Test Description");
            request.setCategory(TicketCategory.TECHNICAL);
            request.setPriority(TicketPriority.HIGH);

            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "VALIDATION_ERROR");
            String response = result.getResponse().getContentAsString();
            assertThat(response).contains("subject");
        }

        @Test
        @DisplayName("should return 400 VALIDATION_ERROR for blank description")
        void shouldReturn400ValidationErrorForBlankDescription() throws Exception {
            CreateTicketRequest request = new CreateTicketRequest();
            request.setCustomerName("Test User");
            request.setCustomerEmail("test@example.com");
            request.setSubject("Test Subject");
            request.setDescription("");
            request.setCategory(TicketCategory.TECHNICAL);
            request.setPriority(TicketPriority.HIGH);

            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "VALIDATION_ERROR");
            String response = result.getResponse().getContentAsString();
            assertThat(response).contains("description");
        }

        @Test
        @DisplayName("should return 400 MALFORMED_REQUEST for bad JSON")
        void shouldReturn400MalformedRequestForBadJson() throws Exception {
            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{ invalid json }"))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "MALFORMED_REQUEST");
        }

        @Test
        @DisplayName("should return 400 for unknown enum value in category")
        void shouldReturn400ForUnknownEnumValueInCategory() throws Exception {
            String invalidJson = """
                {
                    "customerName": "Test User",
                    "customerEmail": "test@example.com",
                    "subject": "Test Subject",
                    "description": "Test Description",
                    "category": "INVALID_CATEGORY",
                    "priority": "HIGH"
                }
                """;

            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(invalidJson))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            // Jackson fails to deserialize invalid enum before validation
            assertErrorResponse(result, 400, "MALFORMED_REQUEST");
        }

        @Test
        @DisplayName("should return 400 for unknown enum value in priority")
        void shouldReturn400ForUnknownEnumValueInPriority() throws Exception {
            String invalidJson = """
                {
                    "customerName": "Test User",
                    "customerEmail": "test@example.com",
                    "subject": "Test Subject",
                    "description": "Test Description",
                    "category": "TECHNICAL",
                    "priority": "INVALID_PRIORITY"
                }
                """;

            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(invalidJson))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "MALFORMED_REQUEST");
        }
    }

    @Nested
    @DisplayName("GET /tickets")
    class ListTicketsTests {

        @Test
        @DisplayName("should return 200 with all seeded tickets")
        void shouldReturn200WithAllTickets() throws Exception {
            mockMvc.perform(get("/tickets"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.error").doesNotExist())
                    .andExpect(jsonPath("$.data").isArray())
                    .andExpect(jsonPath("$.data.length()").value(3))
                    .andExpect(jsonPath("$.data[*].customerName").value(
                            org.hamcrest.Matchers.containsInAnyOrder("Alice Billing", "Bob Technical", "Carol Account")))
                    .andExpect(jsonPath("$.data[*].category").value(
                            org.hamcrest.Matchers.containsInAnyOrder("BILLING", "TECHNICAL", "ACCOUNT")))
                    .andExpect(jsonPath("$.data[*].priority").value(
                            org.hamcrest.Matchers.containsInAnyOrder("HIGH", "URGENT", "LOW")));
        }

        @Test
        @DisplayName("should return 200 with empty array when none exist")
        void shouldReturn200WithEmptyArrayWhenNoneExist() throws Exception {
            // Clean up
            ticketRepository.findAll().forEach(t -> ticketRepository.deleteById(t.getId()));

            mockMvc.perform(get("/tickets"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.error").doesNotExist())
                    .andExpect(jsonPath("$.data").isArray())
                    .andExpect(jsonPath("$.data.length()").value(0));
        }

        @ParameterizedTest
        @MethodSource("singleFilterParams")
        @DisplayName("should filter tickets by status, priority, or category")
        void shouldFilterTicketsBySingleParam(String paramName, String paramValue, int expectedCount, List<String> expectedCustomerNames) throws Exception {
            mockMvc.perform(get("/tickets").param(paramName, paramValue))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.length()").value(expectedCount));

            if (!expectedCustomerNames.isEmpty()) {
                String response = mockMvc.perform(get("/tickets").param(paramName, paramValue))
                        .andReturn().getResponse().getContentAsString();
                for (String name : expectedCustomerNames) {
                    assertThat(response).contains(name);
                }
            }
        }

        static Stream<Arguments> singleFilterParams() {
            return Stream.of(
                    Arguments.of("status", "OPEN", 3, List.of("Alice Billing", "Bob Technical", "Carol Account")),
                    Arguments.of("priority", "HIGH", 1, List.of("Alice Billing")),
                    Arguments.of("priority", "URGENT", 1, List.of("Bob Technical")),
                    Arguments.of("priority", "LOW", 1, List.of("Carol Account")),
                    Arguments.of("category", "BILLING", 1, List.of("Alice Billing")),
                    Arguments.of("category", "TECHNICAL", 1, List.of("Bob Technical")),
                    Arguments.of("category", "ACCOUNT", 1, List.of("Carol Account"))
            );
        }

        @ParameterizedTest
        @MethodSource("combinationFilterParams")
        @DisplayName("should filter tickets by combination of parameters")
        void shouldFilterTicketsByCombination(String param1, String value1, String param2, String value2, int expectedCount, String expectedName) throws Exception {
            mockMvc.perform(get("/tickets").param(param1, value1).param(param2, value2))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.length()").value(expectedCount));

            String response = mockMvc.perform(get("/tickets").param(param1, value1).param(param2, value2))
                    .andReturn().getResponse().getContentAsString();
            assertThat(response).contains(expectedName);
        }

        static Stream<Arguments> combinationFilterParams() {
            return Stream.of(
                    Arguments.of("status", "OPEN", "priority", "HIGH", 1, "Alice Billing"),
                    Arguments.of("status", "OPEN", "category", "TECHNICAL", 1, "Bob Technical"),
                    Arguments.of("priority", "URGENT", "category", "TECHNICAL", 1, "Bob Technical")
            );
        }

        @ParameterizedTest
        @ValueSource(strings = {"INVALID_STATUS", "NOT_A_STATUS", "open"})
        @DisplayName("should return 400 INVALID_PARAMETER for invalid status enum")
        void shouldReturn400ForInvalidStatusEnum(String invalidStatus) throws Exception {
            MvcResult result = mockMvc.perform(get("/tickets").param("status", invalidStatus))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "INVALID_PARAMETER");
        }

        @ParameterizedTest
        @ValueSource(strings = {"INVALID_PRIORITY", "NOT_A_PRIORITY", "high"})
        @DisplayName("should return 400 INVALID_PARAMETER for invalid priority enum")
        void shouldReturn400ForInvalidPriorityEnum(String invalidPriority) throws Exception {
            MvcResult result = mockMvc.perform(get("/tickets").param("priority", invalidPriority))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "INVALID_PARAMETER");
        }

        @ParameterizedTest
        @ValueSource(strings = {"INVALID_CATEGORY", "NOT_A_CATEGORY", "billing"})
        @DisplayName("should return 400 INVALID_PARAMETER for invalid category enum")
        void shouldReturn400ForInvalidCategoryEnum(String invalidCategory) throws Exception {
            MvcResult result = mockMvc.perform(get("/tickets").param("category", invalidCategory))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "INVALID_PARAMETER");
        }
    }

    @Nested
    @DisplayName("GET /tickets/{id}")
    class GetTicketByIdTests {

        @Test
        @DisplayName("should return 200 with the correct ticket")
        void shouldReturn200WithCorrectTicket() throws Exception {
            mockMvc.perform(get("/tickets/{id}", billingHighId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.error").doesNotExist())
                    .andExpect(jsonPath("$.data.id").value(billingHighId.toString()))
                    .andExpect(jsonPath("$.data.customerName").value("Alice Billing"))
                    .andExpect(jsonPath("$.data.customerEmail").value("alice@example.com"))
                    .andExpect(jsonPath("$.data.subject").value("Billing issue"))
                    .andExpect(jsonPath("$.data.category").value("BILLING"))
                    .andExpect(jsonPath("$.data.priority").value("HIGH"))
                    .andExpect(jsonPath("$.data.status").value("OPEN"));
        }

        @Test
        @DisplayName("should return 404 NOT_FOUND for unknown id")
        void shouldReturn404ForUnknownId() throws Exception {
            UUID unknownId = UUID.randomUUID();

            MvcResult result = mockMvc.perform(get("/tickets/{id}", unknownId))
                    .andExpect(status().isNotFound())
                    .andReturn();

            assertErrorResponse(result, 404, "NOT_FOUND");
            String response = result.getResponse().getContentAsString();
            assertThat(response).contains(unknownId.toString());
        }

        @Test
        @DisplayName("should return 400 INVALID_PARAMETER for non-UUID id")
        void shouldReturn400ForNonUuidId() throws Exception {
            MvcResult result = mockMvc.perform(get("/tickets/{id}", "not-a-uuid"))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "INVALID_PARAMETER");
        }
    }

    @Nested
    @DisplayName("PATCH /tickets/{id}")
    class UpdateTicketTests {

        @Test
        @DisplayName("should return 200 changing only provided fields, createdAt unchanged")
        void shouldReturn200ChangingOnlyProvidedFields() throws Exception {
            // Get original ticket
            MvcResult getResult = mockMvc.perform(get("/tickets/{id}", billingHighId))
                    .andExpect(status().isOk())
                    .andReturn();
            String originalResponse = getResult.getResponse().getContentAsString();
            String originalCreatedAt = objectMapper.readTree(originalResponse).get("data").get("createdAt").asText();
            String originalUpdatedAt = objectMapper.readTree(originalResponse).get("data").get("updatedAt").asText();

            // Update only status and assignedTo
            UpdateTicketRequest request = new UpdateTicketRequest();
            request.setStatus(TicketStatus.IN_PROGRESS);
            request.setAssignedTo("Agent Smith");

            MvcResult result = mockMvc.perform(patch("/tickets/{id}", billingHighId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.id").value(billingHighId.toString()))
                    .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"))
                    .andExpect(jsonPath("$.data.assignedTo").value("Agent Smith"))
                    .andExpect(jsonPath("$.data.customerName").value("Alice Billing")) // unchanged
                    .andExpect(jsonPath("$.data.category").value("BILLING")) // unchanged
                    .andReturn();

            // Verify createdAt unchanged, updatedAt changed
            String updatedResponse = result.getResponse().getContentAsString();
            String updatedCreatedAt = objectMapper.readTree(updatedResponse).get("data").get("createdAt").asText();
            String updatedUpdatedAt = objectMapper.readTree(updatedResponse).get("data").get("updatedAt").asText();

            assertThat(updatedCreatedAt).isEqualTo(originalCreatedAt);
            assertThat(updatedUpdatedAt).isNotEqualTo(originalUpdatedAt);
        }

        @Test
        @DisplayName("should allow status changes OPEN to IN_PROGRESS to RESOLVED and to ESCALATED")
        void shouldAllowStatusTransitions() throws Exception {
            // OPEN -> IN_PROGRESS
            UpdateTicketRequest request1 = new UpdateTicketRequest();
            request1.setStatus(TicketStatus.IN_PROGRESS);
            mockMvc.perform(patch("/tickets/{id}", billingHighId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request1)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));

            // IN_PROGRESS -> RESOLVED
            UpdateTicketRequest request2 = new UpdateTicketRequest();
            request2.setStatus(TicketStatus.RESOLVED);
            request2.setResolution("Fixed the billing issue");
            mockMvc.perform(patch("/tickets/{id}", billingHighId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request2)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.status").value("RESOLVED"))
                    .andExpect(jsonPath("$.data.resolution").value("Fixed the billing issue"));

            // RESOLVED -> ESCALATED
            UpdateTicketRequest request3 = new UpdateTicketRequest();
            request3.setStatus(TicketStatus.ESCALATED);
            mockMvc.perform(patch("/tickets/{id}", billingHighId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request3)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.status").value("ESCALATED"));
        }

        @Test
        @DisplayName("should return 404 for unknown id")
        void shouldReturn404ForUnknownId() throws Exception {
            UUID unknownId = UUID.randomUUID();
            UpdateTicketRequest request = new UpdateTicketRequest();
            request.setStatus(TicketStatus.IN_PROGRESS);

            MvcResult result = mockMvc.perform(patch("/tickets/{id}", unknownId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isNotFound())
                    .andReturn();

            assertErrorResponse(result, 404, "NOT_FOUND");
        }

        @Test
        @DisplayName("should return 400 for invalid enum value in body")
        void shouldReturn400ForInvalidEnumValueInBody() throws Exception {
            String invalidJson = """
                {
                    "status": "INVALID_STATUS"
                }
                """;

            MvcResult result = mockMvc.perform(patch("/tickets/{id}", billingHighId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(invalidJson))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            // Jackson fails to deserialize invalid enum
            assertErrorResponse(result, 400, "MALFORMED_REQUEST");
        }

        @Test
        @DisplayName("should not allow overwriting id")
        void shouldNotAllowOverwritingId() throws Exception {
            UUID anotherId = UUID.randomUUID();
            UpdateTicketRequest request = new UpdateTicketRequest();
            request.setCustomerName("New Name");
            // id is not in UpdateTicketRequest, but we verify it doesn't change via response

            MvcResult result = mockMvc.perform(patch("/tickets/{id}", billingHighId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isOk())
                    .andReturn();

            String response = result.getResponse().getContentAsString();
            String responseId = objectMapper.readTree(response).get("data").get("id").asText();
            assertThat(responseId).isEqualTo(billingHighId.toString());
            assertThat(responseId).isNotEqualTo(anotherId.toString());
        }

        @Test
        @DisplayName("should not allow overwriting createdAt")
        void shouldNotAllowOverwritingCreatedAt() throws Exception {
            // Get original
            MvcResult getResult = mockMvc.perform(get("/tickets/{id}", billingHighId))
                    .andExpect(status().isOk())
                    .andReturn();
            String originalCreatedAt = objectMapper.readTree(getResult.getResponse().getContentAsString()).get("data").get("createdAt").asText();

            // Try to update (createdAt is not in UpdateTicketRequest)
            UpdateTicketRequest request = new UpdateTicketRequest();
            request.setCustomerName("New Name");

            MvcResult result = mockMvc.perform(patch("/tickets/{id}", billingHighId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isOk())
                    .andReturn();

            String updatedCreatedAt = objectMapper.readTree(result.getResponse().getContentAsString()).get("data").get("createdAt").asText();
            assertThat(updatedCreatedAt).isEqualTo(originalCreatedAt);
        }

        @ParameterizedTest
        @ValueSource(strings = {"INVALID_CATEGORY", "NOT_A_CATEGORY"})
        @DisplayName("should return 400 for invalid enum value in category")
        void shouldReturn400ForInvalidCategoryInUpdate(String invalidValue) throws Exception {
            String invalidJson = """
                {
                    "category": "%s"
                }
                """.formatted(invalidValue);

            MvcResult result = mockMvc.perform(patch("/tickets/{id}", billingHighId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(invalidJson))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "MALFORMED_REQUEST");
        }

        @ParameterizedTest
        @ValueSource(strings = {"INVALID_PRIORITY", "NOT_A_PRIORITY"})
        @DisplayName("should return 400 for invalid enum value in priority")
        void shouldReturn400ForInvalidPriorityInUpdate(String invalidValue) throws Exception {
            String invalidJson = """
                {
                    "priority": "%s"
                }
                """.formatted(invalidValue);

            MvcResult result = mockMvc.perform(patch("/tickets/{id}", billingHighId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(invalidJson))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "MALFORMED_REQUEST");
        }
    }

    @Nested
    @DisplayName("DELETE /tickets/{id}")
    class DeleteTicketTests {

        @Test
        @DisplayName("should return 200, then GET returns 404 and list excludes it")
        void shouldReturn200ThenGetReturns404AndListExcludesIt() throws Exception {
            // Delete
            mockMvc.perform(delete("/tickets/{id}", billingHighId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.error").doesNotExist());

            // GET returns 404
            mockMvc.perform(get("/tickets/{id}", billingHighId))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));

            // List excludes it
            mockMvc.perform(get("/tickets"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.length()").value(2))
                    .andExpect(jsonPath("$.data[*].id").value(
                            org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem(billingHighId.toString()))));
        }

        @Test
        @DisplayName("should return 404 for unknown id")
        void shouldReturn404ForUnknownId() throws Exception {
            UUID unknownId = UUID.randomUUID();

            MvcResult result = mockMvc.perform(delete("/tickets/{id}", unknownId))
                    .andExpect(status().isNotFound())
                    .andReturn();

            assertErrorResponse(result, 404, "NOT_FOUND");
        }

        @Test
        @DisplayName("deleting twice gives 200 then 404")
        void deletingTwiceGives200Then404() throws Exception {
            UUID newId = createTicketAndGetId("Delete Me", "delete@example.com", "To Delete", "Will be deleted", TicketCategory.GENERAL, TicketPriority.MEDIUM);

            // First delete - 200
            mockMvc.perform(delete("/tickets/{id}", newId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true));

            // Second delete - 404 (since ticket no longer exists)
            MvcResult result = mockMvc.perform(delete("/tickets/{id}", newId))
                    .andExpect(status().isNotFound())
                    .andReturn();

            assertErrorResponse(result, 404, "NOT_FOUND");
        }

        @Test
        @DisplayName("should return 400 INVALID_PARAMETER for non-UUID id")
        void shouldReturn400ForNonUuidId() throws Exception {
            MvcResult result = mockMvc.perform(delete("/tickets/{id}", "not-a-uuid"))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "INVALID_PARAMETER");
        }
    }

    @Nested
    @DisplayName("Cross-cutting error envelope validation")
    class CrossCuttingErrorTests {

        @Test
        @DisplayName("every error has success=false, data=null, error.code and error.message, no stack trace")
        void everyErrorHasCorrectEnvelope() throws Exception {
            // Test VALIDATION_ERROR
            MvcResult result1 = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isBadRequest())
                    .andReturn();
            assertErrorEnvelope(result1, "VALIDATION_ERROR");

            // Test MALFORMED_REQUEST
            MvcResult result2 = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{ invalid }"))
                    .andExpect(status().isBadRequest())
                    .andReturn();
            assertErrorEnvelope(result2, "MALFORMED_REQUEST");

            // Test NOT_FOUND
            MvcResult result3 = mockMvc.perform(get("/tickets/{id}", UUID.randomUUID()))
                    .andExpect(status().isNotFound())
                    .andReturn();
            assertErrorEnvelope(result3, "NOT_FOUND");

            // Test INVALID_PARAMETER
            MvcResult result4 = mockMvc.perform(get("/tickets/{id}", "not-uuid"))
                    .andExpect(status().isBadRequest())
                    .andReturn();
            assertErrorEnvelope(result4, "INVALID_PARAMETER");
        }

        private void assertErrorEnvelope(MvcResult result, String expectedCode) throws Exception {
            String response = result.getResponse().getContentAsString();
            assertThat(response).contains("\"success\":false");
            assertThat(response).contains("\"data\":null");
            assertThat(response).contains("\"code\":\"" + expectedCode + "\"");
            assertThat(response).contains("\"message\"");
            // Jackson error messages include "at [Source: ...]" for JSON location - this is NOT a stack trace
            // Only reject actual Java stack traces (e.g., "at com.", "at org.", "at java.")
            assertThat(response).doesNotContain("stack");
            assertThat(response).doesNotMatch(".*\\bat\\s+\\w+\\..*");
        }
    }
}