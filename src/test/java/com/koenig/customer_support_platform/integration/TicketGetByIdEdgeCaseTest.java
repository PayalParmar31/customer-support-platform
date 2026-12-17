package com.koenig.customer_support_platform.integration;

import com.koenig.customer_support_platform.dto.CreateTicketRequest;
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
@DisplayName("Ticket GET by ID Edge Case Tests")
class TicketGetByIdEdgeCaseTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private ObjectMapper objectMapper;

    private UUID existingTicketId;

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
        existingTicketId = UUID.fromString(objectMapper.readTree(response).get("data").get("id").asText());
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
    @DisplayName("GET /tickets/{id} - UUID format edge cases")
    class UuidFormatTests {

        @Test
        @DisplayName("should accept uppercase UUID")
        void shouldAcceptUppercaseUuid() throws Exception {
            String uppercaseId = existingTicketId.toString().toUpperCase();

            mockMvc.perform(get("/tickets/{id}", uppercaseId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.id").value(existingTicketId.toString()));
        }

        @Test
        @DisplayName("should return 400 for UUID with extra characters")
        void shouldReturn400ForUuidWithExtraChars() throws Exception {
            String invalidId = existingTicketId.toString() + "extra";

            MvcResult result = mockMvc.perform(get("/tickets/{id}", invalidId))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "INVALID_PARAMETER");
        }

        @Test
        @DisplayName("should return 404 for UUID with missing characters (Spring UUID converter behavior)")
        void shouldReturn404ForUuidWithMissingChars() throws Exception {
            String invalidId = existingTicketId.toString().substring(0, 30);

            MvcResult result = mockMvc.perform(get("/tickets/{id}", invalidId))
                    .andExpect(status().isNotFound())
                    .andReturn();

            assertErrorResponse(result, 404, "NOT_FOUND");
        }

        @Test
        @DisplayName("should return 404 for nil UUID")
        void shouldReturn404ForNilUuid() throws Exception {
            UUID nilUuid = new UUID(0, 0);

            MvcResult result = mockMvc.perform(get("/tickets/{id}", nilUuid))
                    .andExpect(status().isNotFound())
                    .andReturn();

            assertErrorResponse(result, 404, "NOT_FOUND");
        }
    }
}