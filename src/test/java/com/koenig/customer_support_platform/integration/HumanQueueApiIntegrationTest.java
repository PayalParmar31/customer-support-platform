package com.koenig.customer_support_platform.integration;

import com.koenig.customer_support_platform.dto.CreateTicketRequest;
import com.koenig.customer_support_platform.dto.HumanQueueRequest;
import com.koenig.customer_support_platform.dto.HumanQueueResponse;
import com.koenig.customer_support_platform.dto.TicketResponse;
import com.koenig.customer_support_platform.entity.EscalationReason;
import com.koenig.customer_support_platform.entity.QueueStatus;
import com.koenig.customer_support_platform.entity.TicketCategory;
import com.koenig.customer_support_platform.entity.TicketPriority;
import com.koenig.customer_support_platform.entity.TicketStatus;
import com.koenig.customer_support_platform.repository.HumanQueueRepository;
import com.koenig.customer_support_platform.repository.TicketRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.UUID;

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
@DisplayName("Human Queue API Integration Tests")
class HumanQueueApiIntegrationTest {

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
    private HumanQueueRepository queueRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() throws Exception {
        // Clean up all existing tickets and queue items
        ticketRepository.findAll().forEach(t -> ticketRepository.deleteById(t.getId()));
        queueRepository.findAll().forEach(q -> queueRepository.deleteById(q.getQueueId()));
    }

    private String toJson(Object obj) throws Exception {
        return objectMapper.registerModule(new JavaTimeModule()).writeValueAsString(obj);
    }

    private UUID createTicket(String customerName, String customerEmail, String subject, String description,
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

    private HumanQueueRequest createQueueRequest(UUID ticketId, TicketPriority priority, TicketCategory category) {
        HumanQueueRequest request = new HumanQueueRequest();
        request.setTicketId(ticketId);
        request.setPriority(priority);
        request.setCategory(category);
        request.setReason(EscalationReason.URGENT_PRIORITY);
        request.setSentiment("frustrated");
        request.setCustomerName("Test User");
        request.setCustomerEmail("test@example.com");
        request.setSubject("Test subject");
        request.setSummary("Test summary");
        request.setAttemptedSteps(List.of());
        request.setSuggestedReply("Suggested reply");
        request.setRecommendedNextAction("Escalate to human");
        request.setSources(List.of());
        return request;
    }

    private void assertErrorResponse(MvcResult result, int expectedStatus, String expectedCode) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(expectedStatus);
        String response = result.getResponse().getContentAsString();
        assertThat(response).contains("\"success\":false");
        assertThat(response).contains("\"code\":\"" + expectedCode + "\"");
        assertThat(response).contains("\"message\"");
        assertThat(response).doesNotContain("stack");
        assertThat(response).doesNotMatch(".*\\bat\\s+\\w+\\..*");
    }

    @Nested
    @DisplayName("End-to-end flow")
    class EndToEndTests {

        @Test
        @DisplayName("should create a ticket, POST to human-queue, and GET shows it")
        void shouldCreateTicketPostToHumanQueueAndGetShowsIt() throws Exception {
            // Create a ticket
            UUID ticketId = createTicket("Alice", "alice@example.com", "Billing issue", "Need refund",
                    TicketCategory.BILLING, TicketPriority.HIGH);

            // POST to human-queue
            HumanQueueRequest request = createQueueRequest(ticketId, TicketPriority.HIGH, TicketCategory.BILLING);
            MvcResult postResult = mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isCreated())
                    .andReturn();

            String postResponse = postResult.getResponse().getContentAsString();
            UUID queueId = UUID.fromString(objectMapper.readTree(postResponse).get("data").get("queueId").asText());

            // GET /human-queue shows it
            MvcResult getResult = mockMvc.perform(get("/human-queue"))
                    .andExpect(status().isOk())
                    .andReturn();

            String getResponse = getResult.getResponse().getContentAsString();
            assertThat(getResponse).contains(queueId.toString());
            assertThat(getResponse).contains(ticketId.toString());
            assertThat(getResponse).contains("\"position\":1");
        }

        @Test
        @DisplayName("POST twice for the same ticket gives 201 then 409")
        void postTwiceForSameTicketGives201Then409() throws Exception {
            // Create a ticket
            UUID ticketId = createTicket("Bob", "bob@example.com", "Technical issue", "Server down",
                    TicketCategory.TECHNICAL, TicketPriority.URGENT);

            // First POST - 201
            HumanQueueRequest request = createQueueRequest(ticketId, TicketPriority.URGENT, TicketCategory.TECHNICAL);
            mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isCreated());

            // Second POST - 409
            MvcResult result = mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isConflict())
                    .andReturn();

            assertErrorResponse(result, 409, "DUPLICATE_QUEUE_ITEM");
        }

        @Test
        @DisplayName("POST for a random UUID gives 404")
        void postForRandomUuidGives404() throws Exception {
            UUID randomId = UUID.randomUUID();
            HumanQueueRequest request = createQueueRequest(randomId, TicketPriority.HIGH, TicketCategory.TECHNICAL);

            MvcResult result = mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isNotFound())
                    .andReturn();

            assertErrorResponse(result, 404, "NOT_FOUND");
        }

        @Test
        @DisplayName("queue order: enqueue a LOW and then an URGENT ticket; GET lists URGENT first")
        void queueOrderUrgentBeforeLow() throws Exception {
            // Create two tickets
            UUID lowTicketId = createTicket("Low Priority", "low@example.com", "Low issue", "Minor issue",
                    TicketCategory.GENERAL, TicketPriority.LOW);
            UUID urgentTicketId = createTicket("Urgent Priority", "urgent@example.com", "Urgent issue", "Critical issue",
                    TicketCategory.TECHNICAL, TicketPriority.URGENT);

            // Enqueue LOW first
            HumanQueueRequest lowRequest = createQueueRequest(lowTicketId, TicketPriority.LOW, TicketCategory.GENERAL);
            mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(lowRequest)))
                    .andExpect(status().isCreated());

            // Enqueue URGENT second
            HumanQueueRequest urgentRequest = createQueueRequest(urgentTicketId, TicketPriority.URGENT, TicketCategory.TECHNICAL);
            mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(urgentRequest)))
                    .andExpect(status().isCreated());

            // GET should list URGENT first
            MvcResult result = mockMvc.perform(get("/human-queue"))
                    .andExpect(status().isOk())
                    .andReturn();

            String response = result.getResponse().getContentAsString();
            // URGENT should appear before LOW in the JSON array
            int urgentIndex = response.indexOf("URGENT");
            int lowIndex = response.indexOf("LOW");
            assertThat(urgentIndex).isLessThan(lowIndex);
        }

        @Test
        @DisplayName("POST does not change the ticket's status")
        void postDoesNotChangeTicketStatus() throws Exception {
            // Create a ticket
            UUID ticketId = createTicket("Carol", "carol@example.com", "Account issue", "Password reset",
                    TicketCategory.ACCOUNT, TicketPriority.MEDIUM);

            // Verify initial status is OPEN
            MvcResult getTicketBefore = mockMvc.perform(get("/tickets/{id}", ticketId))
                    .andExpect(status().isOk())
                    .andReturn();
            String beforeResponse = getTicketBefore.getResponse().getContentAsString();
            assertThat(beforeResponse).contains("\"status\":\"OPEN\"");

            // POST to human-queue
            HumanQueueRequest request = createQueueRequest(ticketId, TicketPriority.MEDIUM, TicketCategory.ACCOUNT);
            mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isCreated());

            // GET /tickets/{id} still shows OPEN
            MvcResult getTicketAfter = mockMvc.perform(get("/tickets/{id}", ticketId))
                    .andExpect(status().isOk())
                    .andReturn();
            String afterResponse = getTicketAfter.getResponse().getContentAsString();
            assertThat(afterResponse).contains("\"status\":\"OPEN\"");
        }
    }

    @Nested
    @DisplayName("Validation error responses")
    class ValidationTests {

        @Test
        @DisplayName("should return 400 for missing ticketId")
        void shouldReturn400ForMissingTicketId() throws Exception {
            HumanQueueRequest request = createQueueRequest(null, TicketPriority.HIGH, TicketCategory.TECHNICAL);

            MvcResult result = mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "VALIDATION_ERROR");
            String response = result.getResponse().getContentAsString();
            assertThat(response).contains("ticketId");
        }

        @Test
        @DisplayName("should return 400 for invalid email")
        void shouldReturn400ForInvalidEmail() throws Exception {
            UUID ticketId = createTicket("Test", "test@example.com", "Subject", "Description",
                    TicketCategory.TECHNICAL, TicketPriority.HIGH);
            HumanQueueRequest request = createQueueRequest(ticketId, TicketPriority.HIGH, TicketCategory.TECHNICAL);
            request.setCustomerEmail("not-an-email");

            MvcResult result = mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "VALIDATION_ERROR");
            String response = result.getResponse().getContentAsString();
            assertThat(response).contains("customerEmail");
        }

        @Test
        @DisplayName("should return 400 for unknown reason enum value")
        void shouldReturn400ForUnknownReasonEnum() throws Exception {
            UUID ticketId = createTicket("Test", "test@example.com", "Subject", "Description",
                    TicketCategory.TECHNICAL, TicketPriority.HIGH);
            String invalidJson = """
                {
                    "ticketId": "%s",
                    "priority": "HIGH",
                    "category": "TECHNICAL",
                    "reason": "INVALID_REASON",
                    "sentiment": "frustrated",
                    "customerName": "Test User",
                    "customerEmail": "test@example.com",
                    "subject": "Test subject",
                    "summary": "Test summary",
                    "recommendedNextAction": "Escalate to human"
                }
                """.formatted(ticketId);

            MvcResult result = mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(invalidJson))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            // Jackson fails to deserialize invalid enum before validation
            assertErrorResponse(result, 400, "MALFORMED_REQUEST");
        }

        @Test
        @DisplayName("should return 400 for malformed JSON")
        void shouldReturn400ForMalformedJson() throws Exception {
            MvcResult result = mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{ invalid json }"))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "MALFORMED_REQUEST");
        }
    }
}