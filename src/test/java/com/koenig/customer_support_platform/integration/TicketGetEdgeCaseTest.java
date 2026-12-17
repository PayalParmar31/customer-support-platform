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
@DisplayName("Ticket GET API Edge Case Tests")
class TicketGetEdgeCaseTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() throws Exception {
        ticketRepository.findAll().forEach(t -> ticketRepository.deleteById(t.getId()));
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

    @Nested
    @DisplayName("GET /tickets - Status parameter validation")
    class StatusParameterTests {

        @Test
        @DisplayName("should return 400 INVALID_PARAMETER for lowercase status")
        void shouldReturn400ForLowercaseStatus() throws Exception {
            MvcResult result = mockMvc.perform(get("/tickets").param("status", "open"))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "INVALID_PARAMETER");
        }

        @Test
        @DisplayName("should return 400 INVALID_PARAMETER for lowercase priority")
        void shouldReturn400ForLowercasePriority() throws Exception {
            MvcResult result = mockMvc.perform(get("/tickets").param("priority", "high"))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "INVALID_PARAMETER");
        }

        @Test
        @DisplayName("should return 400 INVALID_PARAMETER for lowercase category")
        void shouldReturn400ForLowercaseCategory() throws Exception {
            MvcResult result = mockMvc.perform(get("/tickets").param("category", "billing"))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "INVALID_PARAMETER");
        }
    }

    @Nested
    @DisplayName("GET /tickets - Empty and repeated parameters")
    class EmptyRepeatedParamsTests {

        @Test
        @DisplayName("should handle empty status parameter without 500 (treated as missing)")
        void shouldHandleEmptyStatusParam() throws Exception {
            mockMvc.perform(get("/tickets").param("status", ""))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true));
        }

        @Test
        @DisplayName("should handle repeated status parameters without 500")
        void shouldHandleRepeatedStatusParams() throws Exception {
            mockMvc.perform(get("/tickets").param("status", "OPEN").param("status", "IN_PROGRESS"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true));
        }

        @Test
        @DisplayName("should handle empty priority parameter without 500 (treated as missing)")
        void shouldHandleEmptyPriorityParam() throws Exception {
            mockMvc.perform(get("/tickets").param("priority", ""))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true));
        }

        @Test
        @DisplayName("should handle repeated priority parameters without 500")
        void shouldHandleRepeatedPriorityParams() throws Exception {
            mockMvc.perform(get("/tickets").param("priority", "HIGH").param("priority", "URGENT"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true));
        }

        @Test
        @DisplayName("should handle empty category parameter without 500 (treated as missing)")
        void shouldHandleEmptyCategoryParam() throws Exception {
            mockMvc.perform(get("/tickets").param("category", ""))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true));
        }

        @Test
        @DisplayName("should handle repeated category parameters without 500")
        void shouldHandleRepeatedCategoryParams() throws Exception {
            mockMvc.perform(get("/tickets").param("category", "TECHNICAL").param("category", "BILLING"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true));
        }
    }

    @Nested
    @DisplayName("GET /tickets - Large dataset")
    class LargeDatasetTests {

        @Test
        @DisplayName("should handle 200 tickets in store without error")
        void shouldHandle200Tickets() throws Exception {
            // Create 200 tickets
            for (int i = 0; i < 200; i++) {
                CreateTicketRequest request = new CreateTicketRequest();
                request.setCustomerName("User " + i);
                request.setCustomerEmail("user" + i + "@example.com");
                request.setSubject("Subject " + i);
                request.setDescription("Description " + i);
                request.setCategory(TicketCategory.GENERAL);
                request.setPriority(TicketPriority.MEDIUM);
                mockMvc.perform(post("/tickets")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(toJson(request)))
                        .andExpect(status().isCreated());
            }

            // List all - should return 200 tickets
            mockMvc.perform(get("/tickets"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.length()").value(200));
        }
    }
}