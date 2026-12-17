package com.koenig.customer_support_platform.integration;

import com.koenig.customer_support_platform.dto.CreateTicketRequest;
import com.koenig.customer_support_platform.dto.HumanQueueRequest;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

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
@DisplayName("Human Queue API Edge Case Tests")
class HumanQueueEdgeCaseTest {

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
        ticketRepository.findAll().forEach(t -> ticketRepository.deleteById(t.getId()));
        queueRepository.findAll().forEach(q -> queueRepository.deleteById(q.getQueueId()));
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
        assertThat(response).doesNotContain("stack");
        assertThat(response).doesNotMatch(".*\\bat\\s+\\w+\\..*");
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

    @Nested
    @DisplayName("POST /human-queue - Concurrent enqueue")
    class ConcurrentEnqueueTests {

        @Test
        @DisplayName("10 concurrent POSTs for same ticketId: exactly one 201, rest 409")
        void concurrentPostsForSameTicket() throws Exception {
            UUID ticketId = createTicket("Test User", "test@example.com", "Subject", "Description",
                    TicketCategory.TECHNICAL, TicketPriority.HIGH);

            int threadCount = 10;
            ExecutorService executor = Executors.newFixedThreadPool(threadCount);
            CountDownLatch startLatch = new CountDownLatch(1);
            CountDownLatch doneLatch = new CountDownLatch(threadCount);
            AtomicInteger successCount = new AtomicInteger(0);
            AtomicInteger conflictCount = new AtomicInteger(0);
            AtomicInteger otherCount = new AtomicInteger(0);

            for (int i = 0; i < threadCount; i++) {
                executor.submit(() -> {
                    try {
                        startLatch.await();
                        HumanQueueRequest request = createQueueRequest(ticketId, TicketPriority.HIGH, TicketCategory.TECHNICAL);
                        MvcResult result = mockMvc.perform(post("/human-queue")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(toJson(request)))
                                .andReturn();
                        int status = result.getResponse().getStatus();
                        if (status == 201) successCount.incrementAndGet();
                        else if (status == 409) conflictCount.incrementAndGet();
                        else otherCount.incrementAndGet();
                    } catch (Exception e) {
                        otherCount.incrementAndGet();
                    } finally {
                        doneLatch.countDown();
                    }
                });
            }

            startLatch.countDown();
            doneLatch.await();
            executor.shutdown();

            assertThat(successCount.get()).isEqualTo(1);
            assertThat(conflictCount.get()).isEqualTo(threadCount - 1);
            assertThat(otherCount.get()).isEqualTo(0);
        }
    }

    @Nested
    @DisplayName("POST /human-queue - Re-enqueue after DONE")
    class ReEnqueueTests {

        @Test
        @DisplayName("should allow same ticket again after earlier entry is DONE")
        void shouldAllowReEnqueueAfterDone() throws Exception {
            UUID ticketId = createTicket("Test User", "test@example.com", "Subject", "Description",
                    TicketCategory.TECHNICAL, TicketPriority.HIGH);

            // First enqueue
            HumanQueueRequest request = createQueueRequest(ticketId, TicketPriority.HIGH, TicketCategory.TECHNICAL);
            MvcResult result1 = mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isCreated())
                    .andReturn();

            String response1 = result1.getResponse().getContentAsString();
            UUID queueId1 = UUID.fromString(objectMapper.readTree(response1).get("data").get("queueId").asText());

            // Mark first entry as DONE directly in repository
            queueRepository.findById(queueId1).ifPresent(item -> {
                item.setStatus(QueueStatus.DONE);
                queueRepository.save(item);
            });

            // Second enqueue should succeed
            MvcResult result2 = mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isCreated())
                    .andReturn();

            String response2 = result2.getResponse().getContentAsString();
            UUID queueId2 = UUID.fromString(objectMapper.readTree(response2).get("data").get("queueId").asText());
            assertThat(queueId2).isNotEqualTo(queueId1);
        }
    }

    @Nested
    @DisplayName("POST /human-queue - Summary length")
    class SummaryLengthTests {

        @Test
        @DisplayName("should accept summary of exactly 2000 characters")
        void shouldAcceptSummaryOf2000Chars() throws Exception {
            UUID ticketId = createTicket("Test User", "test@example.com", "Subject", "Description",
                    TicketCategory.TECHNICAL, TicketPriority.HIGH);

            HumanQueueRequest request = createQueueRequest(ticketId, TicketPriority.HIGH, TicketCategory.TECHNICAL);
            request.setSummary("a".repeat(2000));

            mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.data.summary").value("a".repeat(2000)));
        }

        @Test
        @DisplayName("should reject summary of 2001 characters")
        void shouldRejectSummaryOf2001Chars() throws Exception {
            UUID ticketId = createTicket("Test User", "test@example.com", "Subject", "Description",
                    TicketCategory.TECHNICAL, TicketPriority.HIGH);

            HumanQueueRequest request = createQueueRequest(ticketId, TicketPriority.HIGH, TicketCategory.TECHNICAL);
            request.setSummary("a".repeat(2001));

            MvcResult result = mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "VALIDATION_ERROR");
            String response = result.getResponse().getContentAsString();
            assertThat(response).contains("summary");
        }
    }

    @Nested
    @DisplayName("POST /human-queue - Customer email validation")
    class CustomerEmailTests {

        @Test
        @DisplayName("should reject invalid customerEmail")
        void shouldRejectInvalidCustomerEmail() throws Exception {
            UUID ticketId = createTicket("Test User", "test@example.com", "Subject", "Description",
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
        @DisplayName("should reject null customerEmail")
        void shouldRejectNullCustomerEmail() throws Exception {
            UUID ticketId = createTicket("Test User", "test@example.com", "Subject", "Description",
                    TicketCategory.TECHNICAL, TicketPriority.HIGH);

            String jsonWithNullEmail = """
                {
                    "ticketId": "%s",
                    "priority": "HIGH",
                    "category": "TECHNICAL",
                    "reason": "URGENT_PRIORITY",
                    "sentiment": "frustrated",
                    "customerName": "Test User",
                    "customerEmail": null,
                    "subject": "Test subject",
                    "summary": "Test summary",
                    "recommendedNextAction": "Escalate to human"
                }
                """.formatted(ticketId);

            MvcResult result = mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonWithNullEmail))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "VALIDATION_ERROR");
            String response = result.getResponse().getContentAsString();
            assertThat(response).contains("customerEmail");
        }
    }

    @Nested
    @DisplayName("GET /human-queue - Position calculation")
    class PositionTests {

        @Test
        @DisplayName("position is 1-based and correct")
        void shouldHaveCorrectPosition() throws Exception {
            UUID ticketId1 = createTicket("User 1", "user1@example.com", "Subject 1", "Desc 1",
                    TicketCategory.GENERAL, TicketPriority.MEDIUM);
            UUID ticketId2 = createTicket("User 2", "user2@example.com", "Subject 2", "Desc 2",
                    TicketCategory.GENERAL, TicketPriority.MEDIUM);
            UUID ticketId3 = createTicket("User 3", "user3@example.com", "Subject 3", "Desc 3",
                    TicketCategory.GENERAL, TicketPriority.MEDIUM);

            // Enqueue three tickets
            mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(createQueueRequest(ticketId1, TicketPriority.MEDIUM, TicketCategory.GENERAL))))
                    .andExpect(status().isCreated());
            MvcResult result2 = mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(createQueueRequest(ticketId2, TicketPriority.MEDIUM, TicketCategory.GENERAL))))
                    .andExpect(status().isCreated())
                    .andReturn();
            MvcResult result3 = mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(createQueueRequest(ticketId3, TicketPriority.MEDIUM, TicketCategory.GENERAL))))
                    .andExpect(status().isCreated())
                    .andReturn();

            String response2 = result2.getResponse().getContentAsString();
            String response3 = result3.getResponse().getContentAsString();
            int position2 = objectMapper.readTree(response2).get("data").get("position").asInt();
            int position3 = objectMapper.readTree(response3).get("data").get("position").asInt();

            assertThat(position2).isEqualTo(2);
            assertThat(position3).isEqualTo(3);
        }

        @Test
        @DisplayName("equal-priority order is stable (FIFO)")
        void shouldHaveStableOrderForEqualPriority() throws Exception {
            UUID ticketId1 = createTicket("User 1", "user1@example.com", "Subject 1", "Desc 1",
                    TicketCategory.GENERAL, TicketPriority.HIGH);
            UUID ticketId2 = createTicket("User 2", "user2@example.com", "Subject 2", "Desc 2",
                    TicketCategory.GENERAL, TicketPriority.HIGH);
            UUID ticketId3 = createTicket("User 3", "user3@example.com", "Subject 3", "Desc 3",
                    TicketCategory.GENERAL, TicketPriority.HIGH);

            // Enqueue three HIGH priority tickets
            mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(createQueueRequest(ticketId1, TicketPriority.HIGH, TicketCategory.GENERAL))))
                    .andExpect(status().isCreated());
            mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(createQueueRequest(ticketId2, TicketPriority.HIGH, TicketCategory.GENERAL))))
                    .andExpect(status().isCreated());
            MvcResult result3 = mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(createQueueRequest(ticketId3, TicketPriority.HIGH, TicketCategory.GENERAL))))
                    .andExpect(status().isCreated())
                    .andReturn();

            // Get list and verify order
            MvcResult listResult = mockMvc.perform(get("/human-queue"))
                    .andExpect(status().isOk())
                    .andReturn();

            String listResponse = listResult.getResponse().getContentAsString();
            // First enqueued should appear first (position 1)
            int id1Index = listResponse.indexOf(ticketId1.toString());
            int id2Index = listResponse.indexOf(ticketId2.toString());
            int id3Index = listResponse.indexOf(ticketId3.toString());

            assertThat(id1Index).isLessThan(id2Index);
            assertThat(id2Index).isLessThan(id3Index);
        }
    }
}