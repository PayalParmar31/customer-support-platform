package com.koenig.customer_support_platform.controller;

import com.koenig.customer_support_platform.dto.ApiResponse;
import com.koenig.customer_support_platform.dto.CreateTicketRequest;
import com.koenig.customer_support_platform.dto.TicketResponse;
import com.koenig.customer_support_platform.dto.UpdateTicketRequest;
import com.koenig.customer_support_platform.entity.Ticket;
import com.koenig.customer_support_platform.entity.TicketCategory;
import com.koenig.customer_support_platform.entity.TicketPriority;
import com.koenig.customer_support_platform.entity.TicketStatus;
import com.koenig.customer_support_platform.exception.TicketNotFoundException;
import com.koenig.customer_support_platform.service.TicketService;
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
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(TicketController.class)
@DisplayName("TicketController")
class TicketControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TicketService ticketService;

    @Autowired
    private ObjectMapper objectMapper;

    private Ticket sampleTicket;
    private UUID sampleId;

    @BeforeEach
    void setUp() {
        sampleId = UUID.randomUUID();
        sampleTicket = new Ticket();
        sampleTicket.setId(sampleId);
        sampleTicket.setCustomerName("John Doe");
        sampleTicket.setCustomerEmail("john@example.com");
        sampleTicket.setSubject("Test subject");
        sampleTicket.setDescription("Test description");
        sampleTicket.setCategory(TicketCategory.TECHNICAL);
        sampleTicket.setPriority(TicketPriority.HIGH);
        sampleTicket.setStatus(TicketStatus.OPEN);
        sampleTicket.setCreatedAt(Instant.parse("2024-01-15T10:00:00Z"));
        sampleTicket.setUpdatedAt(Instant.parse("2024-01-15T10:00:00Z"));
    }

    private String toJson(Object obj) throws Exception {
        return objectMapper.registerModule(new JavaTimeModule()).writeValueAsString(obj);
    }

    private CreateTicketRequest createValidRequest() {
        CreateTicketRequest request = new CreateTicketRequest();
        request.setCustomerName("John Doe");
        request.setCustomerEmail("john@example.com");
        request.setSubject("Test subject");
        request.setDescription("Test description");
        request.setCategory(TicketCategory.TECHNICAL);
        request.setPriority(TicketPriority.HIGH);
        return request;
    }

    @Nested
    @DisplayName("POST /tickets")
    class CreateTicketTests {

        @Test
        @DisplayName("should return 201 with success envelope for valid body")
        void shouldReturn201WithSuccessEnvelopeForValidBody() throws Exception {
            // Arrange
            CreateTicketRequest request = createValidRequest();
            when(ticketService.create(any(CreateTicketRequest.class))).thenReturn(sampleTicket);

            // Act
            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.error").doesNotExist())
                    .andExpect(jsonPath("$.data.id").value(sampleId.toString()))
                    .andExpect(jsonPath("$.data.customerName").value("John Doe"))
                    .andExpect(jsonPath("$.data.customerEmail").value("john@example.com"))
                    .andExpect(jsonPath("$.data.subject").value("Test subject"))
                    .andExpect(jsonPath("$.data.category").value("TECHNICAL"))
                    .andExpect(jsonPath("$.data.priority").value("HIGH"))
                    .andExpect(jsonPath("$.data.status").value("OPEN"))
                    .andReturn();

            // Assert
            verify(ticketService).create(any(CreateTicketRequest.class));
        }

        @Test
        @DisplayName("should return 400 VALIDATION_ERROR when customerName is missing")
        void shouldReturn400ValidationErrorWhenCustomerNameIsMissing() throws Exception {
            // Arrange
            CreateTicketRequest request = createValidRequest();
            request.setCustomerName("");

            // Act & Assert
            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                    .andReturn();

            // Both @NotBlank and @Size trigger for empty string, so field appears twice
            String response = result.getResponse().getContentAsString();
            assertThat(response).contains("customerName");
            // Verify field appears in details (may appear twice due to multiple constraints)
            long count = response.chars().filter(ch -> ch == 'c').count(); // rough check
            assertThat(response).contains("customerName");
        }

        @Test
        @DisplayName("should return 400 VALIDATION_ERROR for invalid customerEmail")
        void shouldReturn400ValidationErrorForInvalidCustomerEmail() throws Exception {
            // Arrange
            CreateTicketRequest request = createValidRequest();
            request.setCustomerEmail("not-an-email");

            // Act & Assert
            mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.error.details[*].field").value("customerEmail"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"invalid", "missing@", "@nodomain", "nodomain@", "space here@example.com"})
        @DisplayName("should return 400 for various invalid email formats")
        void shouldReturn400ForVariousInvalidEmailFormats(String invalidEmail) throws Exception {
            // Arrange
            CreateTicketRequest request = createValidRequest();
            request.setCustomerEmail(invalidEmail);

            // Act & Assert
            mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
        }

        @Test
        @DisplayName("should return 400 when subject exceeds 200 characters")
        void shouldReturn400WhenSubjectExceeds200Characters() throws Exception {
            // Arrange
            CreateTicketRequest request = createValidRequest();
            request.setSubject("a".repeat(201));

            // Act & Assert
            mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.error.details[*].field").value("subject"));
        }

        @Test
        @DisplayName("should return 400 MALFORMED_REQUEST for malformed JSON")
        void shouldReturn400MalformedRequestForMalformedJson() throws Exception {
            // Act & Assert
            mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{ invalid json }"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));
        }

        @Test
        @DisplayName("should return 400 VALIDATION_ERROR when category is missing")
        void shouldReturn400ValidationErrorWhenCategoryIsMissing() throws Exception {
            // Arrange
            CreateTicketRequest request = createValidRequest();
            request.setCategory(null);

            // Act & Assert
            mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.error.details[*].field").value("category"));
        }

        @Test
        @DisplayName("should return 400 VALIDATION_ERROR when priority is missing")
        void shouldReturn400ValidationErrorWhenPriorityIsMissing() throws Exception {
            // Arrange
            CreateTicketRequest request = createValidRequest();
            request.setPriority(null);

            // Act & Assert
            mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.error.details[*].field").value("priority"));
        }
    }

    @Nested
    @DisplayName("GET /tickets")
    class ListTicketsTests {

        @Test
        @DisplayName("should return 200 with list of tickets")
        void shouldReturn200WithListOfTickets() throws Exception {
            // Arrange
            Ticket ticket2 = new Ticket();
            ticket2.setId(UUID.randomUUID());
            ticket2.setCustomerName("Jane Smith");
            ticket2.setCustomerEmail("jane@example.com");
            ticket2.setSubject("Another subject");
            ticket2.setDescription("Another description");
            ticket2.setCategory(TicketCategory.BILLING);
            ticket2.setPriority(TicketPriority.MEDIUM);
            ticket2.setStatus(TicketStatus.IN_PROGRESS);
            ticket2.setCreatedAt(Instant.now());
            ticket2.setUpdatedAt(Instant.now());

            when(ticketService.findAll(any(), any(), any())).thenReturn(List.of(sampleTicket, ticket2));

            // Act & Assert
            mockMvc.perform(get("/tickets"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.error").doesNotExist())
                    .andExpect(jsonPath("$.data").isArray())
                    .andExpect(jsonPath("$.data.length()").value(2));
        }

        @Test
        @DisplayName("should pass status query param to service")
        void shouldPassStatusQueryParamToService() throws Exception {
            // Arrange
            when(ticketService.findAll(any(), any(), any())).thenReturn(List.of());

            // Act
            mockMvc.perform(get("/tickets").param("status", "OPEN"));

            // Assert
            verify(ticketService).findAll(
                    argThat(opt -> opt.isPresent() && opt.get() == TicketStatus.OPEN),
                    any(),
                    any()
            );
        }

        @Test
        @DisplayName("should pass priority query param to service")
        void shouldPassPriorityQueryParamToService() throws Exception {
            // Arrange
            when(ticketService.findAll(any(), any(), any())).thenReturn(List.of());

            // Act
            mockMvc.perform(get("/tickets").param("priority", "HIGH"));

            // Assert
            verify(ticketService).findAll(
                    any(),
                    argThat(opt -> opt.isPresent() && opt.get() == TicketPriority.HIGH),
                    any()
            );
        }

        @Test
        @DisplayName("should pass category query param to service")
        void shouldPassCategoryQueryParamToService() throws Exception {
            // Arrange
            when(ticketService.findAll(any(), any(), any())).thenReturn(List.of());

            // Act
            mockMvc.perform(get("/tickets").param("category", "TECHNICAL"));

            // Assert
            verify(ticketService).findAll(
                    any(),
                    any(),
                    argThat(opt -> opt.isPresent() && opt.get() == TicketCategory.TECHNICAL)
            );
        }

        @Test
        @DisplayName("should return 400 INVALID_PARAMETER for invalid status enum")
        void shouldReturn400InvalidParameterForInvalidStatusEnum() throws Exception {
            // Act & Assert
            mockMvc.perform(get("/tickets").param("status", "INVALID_STATUS"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("INVALID_PARAMETER"));
        }

        @Test
        @DisplayName("should return 400 INVALID_PARAMETER for invalid priority enum")
        void shouldReturn400InvalidParameterForInvalidPriorityEnum() throws Exception {
            // Act & Assert
            mockMvc.perform(get("/tickets").param("priority", "INVALID_PRIORITY"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("INVALID_PARAMETER"));
        }

        @Test
        @DisplayName("should return 400 INVALID_PARAMETER for invalid category enum")
        void shouldReturn400InvalidParameterForInvalidCategoryEnum() throws Exception {
            // Act & Assert
            mockMvc.perform(get("/tickets").param("category", "INVALID_CATEGORY"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("INVALID_PARAMETER"));
        }
    }

    @Nested
    @DisplayName("GET /tickets/{id}")
    class GetTicketByIdTests {

        @Test
        @DisplayName("should return 200 with ticket")
        void shouldReturn200WithTicket() throws Exception {
            // Arrange
            when(ticketService.findById(sampleId)).thenReturn(sampleTicket);

            // Act & Assert
            mockMvc.perform(get("/tickets/{id}", sampleId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.error").doesNotExist())
                    .andExpect(jsonPath("$.data.id").value(sampleId.toString()))
                    .andExpect(jsonPath("$.data.customerName").value("John Doe"));
        }

        @Test
        @DisplayName("should return 404 with NOT_FOUND envelope for unknown id")
        void shouldReturn404WithNotFoundEnvelopeForUnknownId() throws Exception {
            // Arrange
            UUID unknownId = UUID.randomUUID();
            when(ticketService.findById(unknownId)).thenThrow(new TicketNotFoundException(unknownId));

            // Act & Assert
            mockMvc.perform(get("/tickets/{id}", unknownId))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.data").doesNotExist())
                    .andExpect(jsonPath("$.error.code").value("NOT_FOUND"))
                    .andExpect(jsonPath("$.error.message").value("Ticket not found with id: " + unknownId));
        }

        @Test
        @DisplayName("should return 400 INVALID_PARAMETER for non-UUID id")
        void shouldReturn400InvalidParameterForNonUuidId() throws Exception {
            // Act & Assert
            mockMvc.perform(get("/tickets/{id}", "not-a-uuid"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("INVALID_PARAMETER"));
        }
    }

    @Nested
    @DisplayName("PATCH /tickets/{id}")
    class UpdateTicketTests {

        @Test
        @DisplayName("should return 200 with updated ticket for valid partial body")
        void shouldReturn200WithUpdatedTicketForValidPartialBody() throws Exception {
            // Arrange
            UpdateTicketRequest request = new UpdateTicketRequest();
            request.setStatus(TicketStatus.IN_PROGRESS);
            request.setAssignedTo("Agent Smith");

            Ticket updated = new Ticket();
            updated.setId(sampleId);
            updated.setCustomerName("John Doe");
            updated.setCustomerEmail("john@example.com");
            updated.setSubject("Test subject");
            updated.setDescription("Test description");
            updated.setCategory(TicketCategory.TECHNICAL);
            updated.setPriority(TicketPriority.HIGH);
            updated.setStatus(TicketStatus.IN_PROGRESS);
            updated.setAssignedTo("Agent Smith");
            updated.setCreatedAt(Instant.parse("2024-01-15T10:00:00Z"));
            updated.setUpdatedAt(Instant.parse("2024-01-15T11:00:00Z"));

            when(ticketService.update(eq(sampleId), any(UpdateTicketRequest.class))).thenReturn(updated);

            // Act & Assert
            mockMvc.perform(patch("/tickets/{id}", sampleId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.error").doesNotExist())
                    .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"))
                    .andExpect(jsonPath("$.data.assignedTo").value("Agent Smith"));
        }

        @Test
        @DisplayName("should return 404 for unknown id")
        void shouldReturn404ForUnknownId() throws Exception {
            // Arrange
            UUID unknownId = UUID.randomUUID();
            UpdateTicketRequest request = new UpdateTicketRequest();
            request.setStatus(TicketStatus.IN_PROGRESS);
            when(ticketService.update(eq(unknownId), any(UpdateTicketRequest.class)))
                    .thenThrow(new TicketNotFoundException(unknownId));

            // Act & Assert
            mockMvc.perform(patch("/tickets/{id}", unknownId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
        }

        @Test
        @DisplayName("should return 400 for invalid enum value in body")
        void shouldReturn400ForInvalidEnumValueInBody() throws Exception {
            // Arrange - send invalid status value
            String invalidJson = """
                {
                    "status": "INVALID_STATUS"
                }
                """;

            // Act & Assert
            // Note: Jackson fails to deserialize invalid enum before validation,
            // so HttpMessageNotReadableException handler returns MALFORMED_REQUEST
            mockMvc.perform(patch("/tickets/{id}", sampleId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(invalidJson))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));
        }
    }

    @Nested
    @DisplayName("DELETE /tickets/{id}")
    class DeleteTicketTests {

        @Test
        @DisplayName("should return 200 with success envelope")
        void shouldReturn200WithSuccessEnvelope() throws Exception {
            // Arrange
            doNothing().when(ticketService).delete(sampleId);

            // Act & Assert
            mockMvc.perform(delete("/tickets/{id}", sampleId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.error").doesNotExist())
                    .andExpect(jsonPath("$.data").doesNotExist());
        }

        @Test
        @DisplayName("should return 404 for unknown id")
        void shouldReturn404ForUnknownId() throws Exception {
            // Arrange
            UUID unknownId = UUID.randomUUID();
            doThrow(new TicketNotFoundException(unknownId)).when(ticketService).delete(unknownId);

            // Act & Assert
            mockMvc.perform(delete("/tickets/{id}", unknownId))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
        }
    }

    @Nested
    @DisplayName("Unexpected exception handling")
    class ExceptionHandlingTests {

        @Test
        @DisplayName("should return 500 INTERNAL_ERROR with no stack trace for unexpected exception")
        void shouldReturn500InternalErrorWithNoStackTraceForUnexpectedException() throws Exception {
            // Arrange
            when(ticketService.findAll(any(), any(), any()))
                    .thenThrow(new RuntimeException("Database connection failed"));

            // Act & Assert
            mockMvc.perform(get("/tickets"))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("INTERNAL_ERROR"))
                    .andExpect(jsonPath("$.error.message").value("An unexpected error occurred"))
                    .andExpect(result -> {
                        String response = result.getResponse().getContentAsString();
                        assertThat(response).doesNotContain("Database connection failed");
                        assertThat(response).doesNotContain("stack");
                        assertThat(response).doesNotContain("at ");
                    });
        }
    }
}
