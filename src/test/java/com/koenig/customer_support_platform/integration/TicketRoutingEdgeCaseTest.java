package com.koenig.customer_support_platform.integration;

import com.koenig.customer_support_platform.dto.CreateTicketRequest;
import com.koenig.customer_support_platform.entity.TicketCategory;
import com.koenig.customer_support_platform.entity.TicketPriority;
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
@DisplayName("Ticket Routing and Error Edge Case Tests")
class TicketRoutingEdgeCaseTest {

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

    @Nested
    @DisplayName("DELETE /tickets/{id} - Double delete")
    class DoubleDeleteTests {

        @Test
        @DisplayName("should return 200 then 404 for double delete")
        void shouldReturn200Then404ForDoubleDelete() throws Exception {
            // First delete - 200
            mockMvc.perform(delete("/tickets/{id}", ticketId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true));

            // Second delete - 404
            MvcResult result = mockMvc.perform(delete("/tickets/{id}", ticketId))
                    .andExpect(status().isNotFound())
                    .andReturn();

            assertErrorResponse(result, 404, "NOT_FOUND");
        }
    }

    @Nested
    @DisplayName("PUT /tickets/{id} - Method not allowed")
    class PutNotAllowedTests {

        @Test
        @DisplayName("should return 405 for PUT /tickets/{id}")
        void shouldReturn405ForPut() throws Exception {
            MvcResult result = mockMvc.perform(put("/tickets/{id}", ticketId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andReturn();

            // Spring returns 405 for method not allowed
            assertThat(result.getResponse().getStatus()).isEqualTo(405);
        }
    }

    @Nested
    @DisplayName("Unknown routes")
    class UnknownRouteTests {

        @Test
        @DisplayName("should return 404 for unknown route (not 500)")
        void shouldReturn404ForUnknownRoute() throws Exception {
            MvcResult result = mockMvc.perform(get("/unknown/route"))
                    .andReturn();

            assertThat(result.getResponse().getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("should return 404 for unknown route under /tickets")
        void shouldReturn404ForUnknownRouteUnderTickets() throws Exception {
            MvcResult result = mockMvc.perform(get("/tickets/some/unknown/path"))
                    .andReturn();

            assertThat(result.getResponse().getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("No stack traces in responses")
    class NoStackTraceTests {

        @Test
        @DisplayName("should not contain stack trace in validation error")
        void shouldNotContainStackTraceInValidationError() throws Exception {
            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            String response = result.getResponse().getContentAsString();
            assertThat(response).doesNotContain("stack");
            assertThat(response).doesNotMatch(".*\\bat\\s+\\w+\\..*");
        }

        @Test
        @DisplayName("should not contain stack trace in malformed request")
        void shouldNotContainStackTraceInMalformedRequest() throws Exception {
            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{ invalid json }"))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            String response = result.getResponse().getContentAsString();
            assertThat(response).doesNotContain("stack");
            assertThat(response).doesNotMatch(".*\\bat\\s+\\w+\\..*");
        }

        @Test
        @DisplayName("should not contain stack trace in not found error")
        void shouldNotContainStackTraceInNotFound() throws Exception {
            UUID unknownId = UUID.randomUUID();
            MvcResult result = mockMvc.perform(get("/tickets/{id}", unknownId))
                    .andExpect(status().isNotFound())
                    .andReturn();

            String response = result.getResponse().getContentAsString();
            assertThat(response).doesNotContain("stack");
            assertThat(response).doesNotMatch(".*\\bat\\s+\\w+\\..*");
        }

        @Test
        @DisplayName("should not contain stack trace in invalid parameter error")
        void shouldNotContainStackTraceInInvalidParameter() throws Exception {
            MvcResult result = mockMvc.perform(get("/tickets/{id}", "not-a-uuid"))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            String response = result.getResponse().getContentAsString();
            assertThat(response).doesNotContain("stack");
            assertThat(response).doesNotMatch(".*\\bat\\s+\\w+\\..*");
        }
    }
}