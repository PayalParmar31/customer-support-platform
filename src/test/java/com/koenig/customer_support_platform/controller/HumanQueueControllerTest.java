package com.koenig.customer_support_platform.controller;

import com.koenig.customer_support_platform.dto.ApiResponse;
import com.koenig.customer_support_platform.dto.HumanQueueRequest;
import com.koenig.customer_support_platform.dto.HumanQueueResponse;
import com.koenig.customer_support_platform.entity.EscalationReason;
import com.koenig.customer_support_platform.entity.QueueStatus;
import com.koenig.customer_support_platform.entity.TicketCategory;
import com.koenig.customer_support_platform.entity.TicketPriority;
import com.koenig.customer_support_platform.exception.DuplicateQueueItemException;
import com.koenig.customer_support_platform.exception.TicketNotFoundException;
import com.koenig.customer_support_platform.service.HumanQueueService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(HumanQueueController.class)
@DisplayName("HumanQueueController")
class HumanQueueControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HumanQueueService queueService;

    @Autowired
    private ObjectMapper objectMapper;

    private UUID queueId;
    private UUID ticketId;
    private HumanQueueResponse sampleResponse;

    @BeforeEach
    void setUp() {
        queueId = UUID.randomUUID();
        ticketId = UUID.randomUUID();

        sampleResponse = new HumanQueueResponse(
                queueId,
                ticketId,
                TicketPriority.URGENT,
                TicketCategory.TECHNICAL,
                EscalationReason.URGENT_PRIORITY,
                "Test subject",
                "Test summary",
                "Escalate to human",
                QueueStatus.WAITING,
                Instant.parse("2024-01-15T10:00:00Z"),
                1
        );
    }

    private String toJson(Object obj) throws Exception {
        return objectMapper.registerModule(new JavaTimeModule()).writeValueAsString(obj);
    }

    private HumanQueueRequest createValidRequest() {
        HumanQueueRequest request = new HumanQueueRequest();
        request.setTicketId(ticketId);
        request.setPriority(TicketPriority.URGENT);
        request.setCategory(TicketCategory.TECHNICAL);
        request.setReason(EscalationReason.URGENT_PRIORITY);
        request.setSentiment("frustrated");
        request.setCustomerName("John Doe");
        request.setCustomerEmail("john@example.com");
        request.setSubject("Test subject");
        request.setSummary("Test summary");
        request.setAttemptedSteps(List.of("Step 1", "Step 2"));
        request.setSuggestedReply("Suggested reply");
        request.setRecommendedNextAction("Escalate to human");
        request.setSources(List.of("source1", "source2"));
        return request;
    }

    @Nested
    @DisplayName("POST /human-queue")
    class EnqueueTests {

        @Test
        @DisplayName("should return 201 with the envelope for valid body")
        void shouldReturn201WithEnvelopeForValidBody() throws Exception {
            // Arrange
            HumanQueueRequest request = createValidRequest();
            when(queueService.enqueue(any(HumanQueueRequest.class))).thenReturn(sampleResponse);

            // Act & Assert
            mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.error").doesNotExist())
                    .andExpect(jsonPath("$.data.queueId").value(queueId.toString()))
                    .andExpect(jsonPath("$.data.ticketId").value(ticketId.toString()))
                    .andExpect(jsonPath("$.data.priority").value("URGENT"))
                    .andExpect(jsonPath("$.data.category").value("TECHNICAL"))
                    .andExpect(jsonPath("$.data.reason").value("URGENT_PRIORITY"))
                    .andExpect(jsonPath("$.data.subject").value("Test subject"))
                    .andExpect(jsonPath("$.data.summary").value("Test summary"))
                    .andExpect(jsonPath("$.data.recommendedNextAction").value("Escalate to human"))
                    .andExpect(jsonPath("$.data.status").value("WAITING"))
                    .andExpect(jsonPath("$.data.position").value(1));

            verify(queueService).enqueue(any(HumanQueueRequest.class));
        }

        @Test
        @DisplayName("should return 400 VALIDATION_ERROR when ticketId is missing")
        void shouldReturn400ValidationErrorWhenTicketIdIsMissing() throws Exception {
            // Arrange
            HumanQueueRequest request = createValidRequest();
            request.setTicketId(null);

            // Act & Assert
            mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.error.details[*].field").value("ticketId"));
        }

        @Test
        @DisplayName("should return 400 VALIDATION_ERROR for invalid email")
        void shouldReturn400ValidationErrorForInvalidEmail() throws Exception {
            // Arrange
            HumanQueueRequest request = createValidRequest();
            request.setCustomerEmail("not-an-email");

            // Act & Assert
            mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.error.details[*].field").value("customerEmail"));
        }

        @Test
        @DisplayName("should return 400 MALFORMED_REQUEST for unknown reason enum value")
        void shouldReturn400MalformedRequestForUnknownReasonEnum() throws Exception {
            // Arrange - send invalid reason value
            String invalidJson = """
                {
                    "ticketId": "%s",
                    "priority": "URGENT",
                    "category": "TECHNICAL",
                    "reason": "INVALID_REASON",
                    "sentiment": "frustrated",
                    "customerName": "John Doe",
                    "customerEmail": "john@example.com",
                    "subject": "Test subject",
                    "summary": "Test summary",
                    "recommendedNextAction": "Escalate to human"
                }
                """.formatted(ticketId);

            // Act & Assert
            mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(invalidJson))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));
        }

        @Test
        @DisplayName("should return 400 MALFORMED_REQUEST for malformed JSON")
        void shouldReturn400MalformedRequestForMalformedJson() throws Exception {
            // Act & Assert
            mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{ invalid json }"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));
        }

        @Test
        @DisplayName("should return 409 DUPLICATE_QUEUE_ITEM for duplicate ticket")
        void shouldReturn409DuplicateQueueItemForDuplicateTicket() throws Exception {
            // Arrange
            HumanQueueRequest request = createValidRequest();
            when(queueService.enqueue(any(HumanQueueRequest.class)))
                    .thenThrow(new DuplicateQueueItemException(ticketId));

            // Act & Assert
            mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("DUPLICATE_QUEUE_ITEM"))
                    .andExpect(jsonPath("$.error.message").value("Ticket already has an active queue entry (WAITING or CLAIMED): " + ticketId));
        }

        @Test
        @DisplayName("should return 404 NOT_FOUND for unknown ticket")
        void shouldReturn404NotFoundForUnknownTicket() throws Exception {
            // Arrange
            UUID unknownTicketId = UUID.randomUUID();
            HumanQueueRequest request = createValidRequest();
            request.setTicketId(unknownTicketId);
            when(queueService.enqueue(any(HumanQueueRequest.class)))
                    .thenThrow(new TicketNotFoundException(unknownTicketId));

            // Act & Assert
            mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("NOT_FOUND"))
                    .andExpect(jsonPath("$.error.message").value("Ticket not found with id: " + unknownTicketId));
        }

        @ParameterizedTest
        @ValueSource(strings = {"a", "ab", "abc", "abcd"})
        @DisplayName("should return 400 for subject exceeding 200 characters")
        void shouldReturn400ForSubjectExceeding200Characters(String prefix) throws Exception {
            // Arrange
            HumanQueueRequest request = createValidRequest();
            request.setSubject(prefix + "a".repeat(200)); // Total length > 200

            // Act & Assert
            mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.error.details[*].field").value("subject"));
        }

        @Test
        @DisplayName("should return 400 for summary exceeding 2000 characters")
        void shouldReturn400ForSummaryExceeding2000Characters() throws Exception {
            // Arrange
            HumanQueueRequest request = createValidRequest();
            request.setSummary("a".repeat(2001));

            // Act & Assert
            mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.error.details[*].field").value("summary"));
        }

        @Test
        @DisplayName("should return 400 for suggestedReply exceeding 5000 characters")
        void shouldReturn400ForSuggestedReplyExceeding5000Characters() throws Exception {
            // Arrange
            HumanQueueRequest request = createValidRequest();
            request.setSuggestedReply("a".repeat(5001));

            // Act & Assert
            mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.error.details[*].field").value("suggestedReply"));
        }

        @Test
        @DisplayName("should return 400 for recommendedNextAction exceeding 500 characters")
        void shouldReturn400ForRecommendedNextActionExceeding500Characters() throws Exception {
            // Arrange
            HumanQueueRequest request = createValidRequest();
            request.setRecommendedNextAction("a".repeat(501));

            // Act & Assert
            mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.error.details[*].field").value("recommendedNextAction"));
        }

        @Test
        @DisplayName("should return 400 when recommendedNextAction is missing")
        void shouldReturn400WhenRecommendedNextActionIsMissing() throws Exception {
            // Arrange
            HumanQueueRequest request = createValidRequest();
            request.setRecommendedNextAction(null);

            // Act & Assert
            mockMvc.perform(post("/human-queue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.error.details[*].field").value("recommendedNextAction"));
        }
    }

    @Nested
    @DisplayName("GET /human-queue")
    class ListTests {

        @Test
        @DisplayName("should return 200 with the list of queue items")
        void shouldReturn200WithListOfQueueItems() throws Exception {
            // Arrange
            HumanQueueResponse response2 = new HumanQueueResponse(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    TicketPriority.HIGH,
                    TicketCategory.BILLING,
                    EscalationReason.CUSTOMER_REQUESTED_HUMAN,
                    "Another subject",
                    "Another summary",
                    "Handle billing",
                    QueueStatus.CLAIMED,
                    Instant.parse("2024-01-15T11:00:00Z"),
                    2
            );
            when(queueService.list()).thenReturn(List.of(sampleResponse, response2));

            // Act & Assert
            mockMvc.perform(get("/human-queue"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.error").doesNotExist())
                    .andExpect(jsonPath("$.data").isArray())
                    .andExpect(jsonPath("$.data.length()").value(2))
                    .andExpect(jsonPath("$.data[0].queueId").value(queueId.toString()))
                    .andExpect(jsonPath("$.data[1].priority").value("HIGH"));
        }

        @Test
        @DisplayName("should return 200 with empty array when queue is empty")
        void shouldReturn200WithEmptyArrayWhenQueueIsEmpty() throws Exception {
            // Arrange
            when(queueService.list()).thenReturn(List.of());

            // Act & Assert
            mockMvc.perform(get("/human-queue"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.error").doesNotExist())
                    .andExpect(jsonPath("$.data").isArray())
                    .andExpect(jsonPath("$.data.length()").value(0));
        }
    }
}