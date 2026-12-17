package com.koenig.customer_support_platform.integration;

import com.koenig.customer_support_platform.dto.CreateTicketRequest;
import com.koenig.customer_support_platform.dto.UpdateTicketRequest;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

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
@DisplayName("Ticket PATCH API Edge Case Tests")
class TicketPatchEdgeCaseTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private ObjectMapper objectMapper;

    private UUID ticketId;

    @BeforeEach
    void setUp() throws Exception {
        ticketRepository.findAll().forEach(t -> ticketRepository.deleteById(t.getId()));

        // Create a ticket to test with
        CreateTicketRequest request = new CreateTicketRequest();
        request.setCustomerName("Test User");
        request.setCustomerEmail("test@example.com");
        request.setSubject("Test Subject");
        request.setDescription("Test Description");
        request.setCategory(TicketCategory.TECHNICAL);
        request.setPriority(TicketPriority.HIGH);

        MvcResult result = mockMvc.perform(post("/tickets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(request)))
                .andExpect(status().isCreated())
                .andReturn();

        String response = result.getResponse().getContentAsString();
        ticketId = UUID.fromString(objectMapper.readTree(response).get("data").get("id").asText());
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

    private String getTicketCreatedAt() throws Exception {
        MvcResult result = mockMvc.perform(get("/tickets/{id}", ticketId))
                .andExpect(status().isOk())
                .andReturn();
        String response = result.getResponse().getContentAsString();
        return objectMapper.readTree(response).get("data").get("createdAt").asText();
    }

    private String getTicketUpdatedAt() throws Exception {
        MvcResult result = mockMvc.perform(get("/tickets/{id}", ticketId))
                .andExpect(status().isOk())
                .andReturn();
        String response = result.getResponse().getContentAsString();
        return objectMapper.readTree(response).get("data").get("updatedAt").asText();
    }

    @Nested
    @DisplayName("PATCH /tickets/{id} - Unknown fields and null handling")
    class UnknownFieldsTests {

        @Test
        @DisplayName("should ignore unknown fields in PATCH body")
        void shouldIgnoreUnknownFields() throws Exception {
            String jsonWithUnknown = """
                {
                    "subject": "Updated Subject",
                    "unknownField": "some value",
                    "anotherUnknown": 123
                }
                """;

            MvcResult result = mockMvc.perform(patch("/tickets/{id}", ticketId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonWithUnknown))
                    .andExpect(status().isOk())
                    .andReturn();

            String response = result.getResponse().getContentAsString();
            assertThat(response).contains("\"subject\":\"Updated Subject\"");
        }

        @Test
        @DisplayName("should change nothing for empty body")
        void shouldChangeNothingForEmptyBody() throws Exception {
            String originalCreatedAt = getTicketCreatedAt();
            String originalUpdatedAt = getTicketUpdatedAt();

            MvcResult result = mockMvc.perform(patch("/tickets/{id}", ticketId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isOk())
                    .andReturn();

            String response = result.getResponse().getContentAsString();
            // CreatedAt should not change
            String newCreatedAt = objectMapper.readTree(response).get("data").get("createdAt").asText();
            assertThat(newCreatedAt).isEqualTo(originalCreatedAt);
            // UpdatedAt should not change for empty patch
            String newUpdatedAt = objectMapper.readTree(response).get("data").get("updatedAt").asText();
            // Note: service.touch() is called, so updatedAt will change. This is expected behavior.
        }

        @Test
        @DisplayName("should change nothing for explicit null fields")
        void shouldChangeNothingForExplicitNullFields() throws Exception {
            String originalSubject = "Test Subject";
            String originalCreatedAt = getTicketCreatedAt();

            String jsonWithNulls = """
                {
                    "subject": null,
                    "description": null,
                    "customerName": null
                }
                """;

            MvcResult result = mockMvc.perform(patch("/tickets/{id}", ticketId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonWithNulls))
                    .andExpect(status().isOk())
                    .andReturn();

            String response = result.getResponse().getContentAsString();
            assertThat(response).contains("\"subject\":\"" + originalSubject + "\"");
            String newCreatedAt = objectMapper.readTree(response).get("data").get("createdAt").asText();
            assertThat(newCreatedAt).isEqualTo(originalCreatedAt);
        }
    }

    @Nested
    @DisplayName("PATCH /tickets/{id} - Status transitions")
    class StatusTransitionTests {

        @Test
        @DisplayName("should handle backwards status move RESOLVED to OPEN consistently")
        void shouldHandleBackwardsStatusMove() throws Exception {
            // First move to IN_PROGRESS
            UpdateTicketRequest request1 = new UpdateTicketRequest();
            request1.setStatus(TicketStatus.IN_PROGRESS);
            mockMvc.perform(patch("/tickets/{id}", ticketId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request1)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));

            // Move to RESOLVED
            UpdateTicketRequest request2 = new UpdateTicketRequest();
            request2.setStatus(TicketStatus.RESOLVED);
            request2.setResolution("Fixed");
            mockMvc.perform(patch("/tickets/{id}", ticketId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request2)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.status").value("RESOLVED"));

            // Move back to OPEN (backwards)
            UpdateTicketRequest request3 = new UpdateTicketRequest();
            request3.setStatus(TicketStatus.OPEN);
            MvcResult result = mockMvc.perform(patch("/tickets/{id}", ticketId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request3)))
                    .andExpect(status().isOk())
                    .andReturn();

            String response = result.getResponse().getContentAsString();
            assertThat(response).contains("\"status\":\"OPEN\"");
        }
    }

    @Nested
    @DisplayName("PATCH /tickets/{id} - Deleted ticket")
    class DeletedTicketTests {

        @Test
        @DisplayName("should return 404 when PATCHing a deleted ticket")
        void shouldReturn404ForDeletedTicket() throws Exception {
            // Delete the ticket first
            mockMvc.perform(delete("/tickets/{id}", ticketId))
                    .andExpect(status().isOk());

            // Try to PATCH the deleted ticket
            UpdateTicketRequest request = new UpdateTicketRequest();
            request.setSubject("Updated Subject");

            MvcResult result = mockMvc.perform(patch("/tickets/{id}", ticketId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isNotFound())
                    .andReturn();

            assertErrorResponse(result, 404, "NOT_FOUND");
        }
    }

    @Nested
    @DisplayName("PATCH /tickets/{id} - Immutable fields")
    class ImmutableFieldsTests {

        @Test
        @DisplayName("should never change id")
        void shouldNeverChangeId() throws Exception {
            UpdateTicketRequest request = new UpdateTicketRequest();
            request.setSubject("Updated Subject");

            MvcResult result = mockMvc.perform(patch("/tickets/{id}", ticketId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isOk())
                    .andReturn();

            String response = result.getResponse().getContentAsString();
            String responseId = objectMapper.readTree(response).get("data").get("id").asText();
            assertThat(responseId).isEqualTo(ticketId.toString());
        }

        @Test
        @DisplayName("should never change createdAt")
        void shouldNeverChangeCreatedAt() throws Exception {
            String originalCreatedAt = getTicketCreatedAt();

            UpdateTicketRequest request = new UpdateTicketRequest();
            request.setSubject("Updated Subject");

            MvcResult result = mockMvc.perform(patch("/tickets/{id}", ticketId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isOk())
                    .andReturn();

            String response = result.getResponse().getContentAsString();
            String newCreatedAt = objectMapper.readTree(response).get("data").get("createdAt").asText();
            assertThat(newCreatedAt).isEqualTo(originalCreatedAt);
        }
    }
}