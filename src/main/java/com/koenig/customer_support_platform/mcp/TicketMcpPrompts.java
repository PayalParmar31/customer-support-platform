package com.koenig.customer_support_platform.mcp;

import io.modelcontextprotocol.spec.McpSchema;
import org.springframework.ai.mcp.annotation.McpArg;
import org.springframework.ai.mcp.annotation.McpPrompt;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class TicketMcpPrompts {

    @McpPrompt(name = "triage-ticket", description = "Triage a customer message by category and urgency. Returns JSON with category and priority.")
    public McpSchema.GetPromptResult triageTicket(
            @McpArg(name = "message", description = "The customer's message to triage", required = true) String message) {
        String prompt = """
                You are a customer support triage assistant. Analyze the following customer message and determine:
                1. The ticket category: BILLING, TECHNICAL, ACCOUNT, GENERAL, or OTHER
                2. The urgency/priority: LOW, MEDIUM, HIGH, or URGENT

                Customer message:
                """ + message + """

                Return ONLY a JSON object with this exact structure:
                {
                  "category": "CATEGORY_NAME",
                  "priority": "PRIORITY_NAME",
                  "reasoning": "Brief explanation of your decision"
                }

                Use the ticket-triage skill methodology: assess the customer's intent, emotional tone, and business impact to determine category and urgency.
                """;

        return McpSchema.GetPromptResult.builder(List.of(
                new McpSchema.PromptMessage(McpSchema.Role.USER, McpSchema.TextContent.builder(prompt).build())
        )).description("Triage customer message into category and priority").build();
    }

    @McpPrompt(name = "draft-reply", description = "Fetch a ticket and draft an initial customer reply using research.")
    public McpSchema.GetPromptResult draftReply(
            @McpArg(name = "ticketId", description = "UUID of the ticket to reply to", required = true) String ticketId) {
        String prompt = "You are a customer support agent. Follow these steps to draft a reply:\n\n" +
                "STEP 1: Call the `get_ticket` tool with ticket ID: " + ticketId + " to fetch the ticket details.\n\n" +
                "STEP 2: Analyze the ticket - note the customer's issue, category, priority, and any previous context.\n\n" +
                "STEP 3: Use the support-researcher agent methodology to research and draft an initial reply:\n" +
                "- Acknowledge the customer's issue empathetically\n" +
                "- Provide a clear summary of what you understand their problem to be\n" +
                "- Outline next steps or ask clarifying questions if needed\n" +
                "- Set expectations for resolution timeline based on priority\n" +
                "- Be professional, helpful, and specific to their issue\n\n" +
                "STEP 4: Return the drafted reply as plain text, ready to send to the customer.\n\n" +
                "Begin by calling get_ticket with the provided ticket ID.";

        return McpSchema.GetPromptResult.builder(List.of(
                new McpSchema.PromptMessage(McpSchema.Role.USER, McpSchema.TextContent.builder(prompt).build())
        )).description("Draft an initial reply for a ticket").build();
    }

    @McpPrompt(name = "escalate-ticket", description = "Escalate a ticket to ESCALATED status and write a handoff summary.")
    public McpSchema.GetPromptResult escalateTicket(
            @McpArg(name = "ticketId", description = "UUID of the ticket to escalate", required = true) String ticketId,
            @McpArg(name = "reason", description = "Reason for escalation", required = true) String reason) {
        String prompt = "You are a customer support lead. Escalate the ticket with the following steps:\n\n" +
                "STEP 1: Call the `update_ticket` tool with:\n" +
                "- id: " + ticketId + "\n" +
                "- status: ESCALATED\n\n" +
                "STEP 2: Write a concise handoff summary for the escalation team that includes:\n" +
                "- Ticket ID: " + ticketId + "\n" +
                "- Escalation reason: " + reason + "\n" +
                "- Key details from the ticket (customer, issue summary, priority, category)\n" +
                "- Any actions already taken\n" +
                "- What the escalation team needs to do\n" +
                "- Suggested next steps\n\n" +
                "STEP 3: Return the handoff summary as plain text.\n\n" +
                "Begin by calling update_ticket to set the status to ESCALATED.";

        return McpSchema.GetPromptResult.builder(List.of(
                new McpSchema.PromptMessage(McpSchema.Role.USER, McpSchema.TextContent.builder(prompt).build())
        )).description("Escalate a ticket and create a handoff summary").build();
    }

    @McpPrompt(name = "daily-queue-summary", description = "Generate a daily summary of the ticket queue: counts by priority, oldest unresolved tickets, and tickets needing escalation.")
    public McpSchema.GetPromptResult dailyQueueSummary() {
        String prompt = """
                You are a customer support team lead generating a daily queue summary. Follow these steps:

                STEP 1: Read the `ticket://queue` resource to get the live ticket queue (all OPEN, IN_PROGRESS, and ESCALATED tickets ordered by priority then age).

                STEP 2: Analyze the queue and generate a summary report with:

                **Ticket Counts by Priority:**
                - URGENT: [count]
                - HIGH: [count]
                - MEDIUM: [count]
                - LOW: [count]
                - TOTAL: [count]

                **Oldest Unresolved Tickets (top 5):**
                List the 5 oldest tickets by createdAt that are still OPEN or IN_PROGRESS, including:
                - Ticket ID
                - Customer name
                - Subject
                - Priority
                - Age (days since created)

                **Tickets Needing Escalation:**
                Identify tickets that should be escalated based on:
                - URGENT tickets older than 4 hours
                - HIGH tickets older than 24 hours
                - Any ticket in IN_PROGRESS for more than 48 hours without resolution
                - Tickets with no assigned agent that are HIGH or URGENT

                **Recommended Actions:**
                Brief bullet points of what the team should focus on today.

                STEP 3: Return the complete summary as formatted plain text.

                Begin by reading the ticket://queue resource.
                """;

        return McpSchema.GetPromptResult.builder(List.of(
                new McpSchema.PromptMessage(McpSchema.Role.USER, McpSchema.TextContent.builder(prompt).build())
        )).description("Generate daily ticket queue summary").build();
    }
}