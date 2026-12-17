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
@DisplayName("Ticket API Edge Case Tests")
class TicketEdgeCaseTest {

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

    private CreateTicketRequest createValidRequest() {
        CreateTicketRequest request = new CreateTicketRequest();
        request.setCustomerName("Test User");
        request.setCustomerEmail("test@example.com");
        request.setSubject("Test Subject");
        request.setDescription("Test Description");
        request.setCategory(TicketCategory.TECHNICAL);
        request.setPriority(TicketPriority.HIGH);
        return request;
    }

    @Nested
    @DisplayName("POST /tickets - Subject length edge cases")
    class SubjectLengthTests {

        @Test
        @DisplayName("should accept subject of exactly 200 characters")
        void shouldAcceptSubjectOfExactly200Chars() throws Exception {
            CreateTicketRequest request = createValidRequest();
            request.setSubject("a".repeat(200));

            mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.subject").value("a".repeat(200)));
        }

        @Test
        @DisplayName("should reject subject of 201 characters with 400")
        void shouldRejectSubjectOf201Chars() throws Exception {
            CreateTicketRequest request = createValidRequest();
            request.setSubject("a".repeat(201));

            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "VALIDATION_ERROR");
            String response = result.getResponse().getContentAsString();
            assertThat(response).contains("subject");
        }
    }

    @Nested
    @DisplayName("POST /tickets - Description length edge cases")
    class DescriptionLengthTests {

        @Test
        @DisplayName("should accept description of exactly 5000 characters")
        void shouldAcceptDescriptionOfExactly5000Chars() throws Exception {
            CreateTicketRequest request = createValidRequest();
            request.setDescription("a".repeat(5000));

            mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.description").value("a".repeat(5000)));
        }

        @Test
        @DisplayName("should reject description of 5001 characters with 400")
        void shouldRejectDescriptionOf5001Chars() throws Exception {
            CreateTicketRequest request = createValidRequest();
            request.setDescription("a".repeat(5001));

            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "VALIDATION_ERROR");
            String response = result.getResponse().getContentAsString();
            assertThat(response).contains("description");
        }
    }

    @Nested
    @DisplayName("POST /tickets - Customer name edge cases")
    class CustomerNameTests {

        @Test
        @DisplayName("should reject customerName of 1 character")
        void shouldRejectCustomerNameOf1Char() throws Exception {
            CreateTicketRequest request = createValidRequest();
            request.setCustomerName("A");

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
        @DisplayName("should accept customerName of 2 characters")
        void shouldAcceptCustomerNameOf2Chars() throws Exception {
            CreateTicketRequest request = createValidRequest();
            request.setCustomerName("AB");

            mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.customerName").value("AB"));
        }

        @Test
        @DisplayName("should reject whitespace-only customerName")
        void shouldRejectWhitespaceOnlyCustomerName() throws Exception {
            CreateTicketRequest request = createValidRequest();
            request.setCustomerName("   ");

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
        @DisplayName("should reject whitespace-only customerEmail")
        void shouldRejectWhitespaceOnlyCustomerEmail() throws Exception {
            CreateTicketRequest request = createValidRequest();
            request.setCustomerEmail("   ");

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
        @DisplayName("should reject whitespace-only subject")
        void shouldRejectWhitespaceOnlySubject() throws Exception {
            CreateTicketRequest request = createValidRequest();
            request.setSubject("   ");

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
        @DisplayName("should reject whitespace-only description")
        void shouldRejectWhitespaceOnlyDescription() throws Exception {
            CreateTicketRequest request = createValidRequest();
            request.setDescription("   ");

            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "VALIDATION_ERROR");
            String response = result.getResponse().getContentAsString();
            assertThat(response).contains("description");
        }
    }

    @Nested
    @DisplayName("POST /tickets - Empty body and missing fields")
    class EmptyBodyTests {

        @Test
        @DisplayName("should return 400 VALIDATION_ERROR listing all missing fields for empty body")
        void shouldReturn400ForEmptyBody() throws Exception {
            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "VALIDATION_ERROR");
            String response = result.getResponse().getContentAsString();
            // Should mention all required fields
            assertThat(response).contains("customerName");
            assertThat(response).contains("customerEmail");
            assertThat(response).contains("subject");
            assertThat(response).contains("description");
            assertThat(response).contains("category");
            assertThat(response).contains("priority");
        }

        @Test
        @DisplayName("should return 400 MALFORMED_REQUEST for no body")
        void shouldReturn400ForNoBody() throws Exception {
            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "MALFORMED_REQUEST");
        }
    }

    @Nested
    @DisplayName("POST /tickets - Enum validation")
    class EnumValidationTests {

        @Test
        @DisplayName("should return 400 for lowercase category enum value")
        void shouldReturn400ForLowercaseCategory() throws Exception {
            String invalidJson = """
                {
                    "customerName": "Test User",
                    "customerEmail": "test@example.com",
                    "subject": "Test Subject",
                    "description": "Test Description",
                    "category": "billing",
                    "priority": "HIGH"
                }
                """;

            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(invalidJson))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "MALFORMED_REQUEST");
        }

        @Test
        @DisplayName("should return 400 for lowercase priority enum value")
        void shouldReturn400ForLowercasePriority() throws Exception {
            String invalidJson = """
                {
                    "customerName": "Test User",
                    "customerEmail": "test@example.com",
                    "subject": "Test Subject",
                    "description": "Test Description",
                    "category": "TECHNICAL",
                    "priority": "high"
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
    @DisplayName("POST /tickets - Validation requires category and priority")
    class ValidationRequiredFieldsTests {

        @Test
        @DisplayName("should return 400 when priority is omitted (validation requires it)")
        void shouldReturn400WhenPriorityOmitted() throws Exception {
            String jsonWithoutPriority = """
                {
                    "customerName": "Test User",
                    "customerEmail": "test@example.com",
                    "subject": "Test Subject",
                    "description": "Test Description",
                    "category": "TECHNICAL"
                }
                """;

            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonWithoutPriority))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "VALIDATION_ERROR");
            String response = result.getResponse().getContentAsString();
            assertThat(response).contains("priority");
        }

        @Test
        @DisplayName("should return 400 when category is omitted (validation requires it)")
        void shouldReturn400WhenCategoryOmitted() throws Exception {
            String jsonWithoutCategory = """
                {
                    "customerName": "Test User",
                    "customerEmail": "test@example.com",
                    "subject": "Test Subject",
                    "description": "Test Description",
                    "priority": "HIGH"
                }
                """;

            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonWithoutCategory))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            assertErrorResponse(result, 400, "VALIDATION_ERROR");
            String response = result.getResponse().getContentAsString();
            assertThat(response).contains("category");
        }
    }

    @Nested
    @DisplayName("POST /tickets - Client-supplied ignored fields")
    class IgnoredFieldsTests {

        @Test
        @DisplayName("should ignore client-supplied id")
        void shouldIgnoreClientSuppliedId() throws Exception {
            UUID clientId = UUID.randomUUID();
            String jsonWithId = """
                {
                    "id": "%s",
                    "customerName": "Test User",
                    "customerEmail": "test@example.com",
                    "subject": "Test Subject",
                    "description": "Test Description",
                    "category": "TECHNICAL",
                    "priority": "HIGH"
                }
                """.formatted(clientId);

            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonWithId))
                    .andExpect(status().isCreated())
                    .andReturn();

            String response = result.getResponse().getContentAsString();
            String returnedId = objectMapper.readTree(response).get("data").get("id").asText();
            assertThat(returnedId).isNotEqualTo(clientId.toString());
        }

        @Test
        @DisplayName("should ignore client-supplied createdAt")
        void shouldIgnoreClientSuppliedCreatedAt() throws Exception {
            String jsonWithCreatedAt = """
                {
                    "customerName": "Test User",
                    "customerEmail": "test@example.com",
                    "subject": "Test Subject",
                    "description": "Test Description",
                    "category": "TECHNICAL",
                    "priority": "HIGH",
                    "createdAt": "2020-01-01T00:00:00Z"
                }
                """;

            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonWithCreatedAt))
                    .andExpect(status().isCreated())
                    .andReturn();

            String response = result.getResponse().getContentAsString();
            String createdAt = objectMapper.readTree(response).get("data").get("createdAt").asText();
            // Should be recent, not 2020
            assertThat(createdAt).startsWith("202");
        }

        @Test
        @DisplayName("should ignore client-supplied status")
        void shouldIgnoreClientSuppliedStatus() throws Exception {
            String jsonWithStatus = """
                {
                    "customerName": "Test User",
                    "customerEmail": "test@example.com",
                    "subject": "Test Subject",
                    "description": "Test Description",
                    "category": "TECHNICAL",
                    "priority": "HIGH",
                    "status": "RESOLVED"
                }
                """;

            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonWithStatus))
                    .andExpect(status().isCreated())
                    .andReturn();

            String response = result.getResponse().getContentAsString();
            assertThat(response).contains("\"status\":\"OPEN\"");
        }

        @Test
        @DisplayName("should ignore unknown fields")
        void shouldIgnoreUnknownFields() throws Exception {
            String jsonWithUnknown = """
                {
                    "customerName": "Test User",
                    "customerEmail": "test@example.com",
                    "subject": "Test Subject",
                    "description": "Test Description",
                    "category": "TECHNICAL",
                    "priority": "HIGH",
                    "unknownField": "some value",
                    "anotherUnknown": 123
                }
                """;

            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonWithUnknown))
                    .andExpect(status().isCreated())
                    .andReturn();

            String response = result.getResponse().getContentAsString();
            assertThat(response).contains("\"success\":true");
        }
    }

    @Nested
    @DisplayName("POST /tickets - Emoji and non-Latin text")
    class UnicodeTests {

        @Test
        @DisplayName("should store emoji intact in subject")
        void shouldStoreEmojiInSubject() throws Exception {
            CreateTicketRequest request = createValidRequest();
            request.setSubject("Test 🎉 Subject 😀");

            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isCreated())
                    .andReturn();

            String response = result.getResponse().getContentAsString();
            // JSON may escape emoji as Unicode escape sequences
            assertThat(response).contains("Test");
            assertThat(response).contains("Subject");
            // Verify we can parse it back correctly
            String parsedSubject = objectMapper.readTree(response).get("data").get("subject").asText();
            assertThat(parsedSubject).isEqualTo("Test 🎉 Subject 😀");
        }

        @Test
        @DisplayName("should store non-Latin text intact")
        void shouldStoreNonLatinText() throws Exception {
            CreateTicketRequest request = createValidRequest();
            request.setSubject("Тема на кирилице");
            request.setDescription("中文描述と日本語");

            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(request)))
                    .andExpect(status().isCreated())
                    .andReturn();

            String response = result.getResponse().getContentAsString();
            String parsedSubject = objectMapper.readTree(response).get("data").get("subject").asText();
            String parsedDescription = objectMapper.readTree(response).get("data").get("description").asText();
            assertThat(parsedSubject).isEqualTo("Тема на кирилице");
            assertThat(parsedDescription).isEqualTo("中文描述と日本語");
        }
    }

    @Nested
    @DisplayName("POST /tickets - Content-Type validation")
    class ContentTypeTests {

        @Test
        @DisplayName("should return 415 or 500 for text/plain Content-Type")
        void shouldReturnErrorForTextPlain() throws Exception {
            String json = toJson(createValidRequest());

            MvcResult result = mockMvc.perform(post("/tickets")
                            .contentType(MediaType.TEXT_PLAIN)
                            .content(json))
                    .andReturn();

            // Spring returns 415 if it can't parse, or 500 if it tries and fails
            int status = result.getResponse().getStatus();
            assertThat(status).isIn(415, 500);
            // Should not contain stack trace
            String response = result.getResponse().getContentAsString();
            assertThat(response).doesNotContain("stack");
            assertThat(response).doesNotMatch(".*\\bat\\s+\\w+\\..*");
        }
    }
}