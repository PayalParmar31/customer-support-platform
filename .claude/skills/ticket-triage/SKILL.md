---
name: ticket-triage
description: Triage an incoming customer support message by classifying its topic
  and urgency. Use when asked to triage, categorize, prioritize, classify, or
  route a support ticket, customer email, chat message, or complaint, or when a
  new ticket arrives and needs a category, priority, or escalation decision.
allowed-tools: Read Grep
---

## Valid values (source of truth: the Ticket API enums)

### TicketCategory
!`cat src/main/java/com/koenig/customer_support_platform/entity/TicketCategory.java`

### TicketPriority
!`cat src/main/java/com/koenig/customer_support_platform/entity/TicketPriority.java`

You must only output values that exist in the enums above.

## Triage procedure

Read the customer message carefully, then decide each item below.

### 1. Topic (category)
- BILLING: charges, refunds, invoices, payment failures, subscription pricing
- TECHNICAL: bugs, errors, outages, crashes, performance, integration problems
- ACCOUNT: login, password reset, access, profile changes, account deletion
- GENERAL: how-to questions, feature questions, feedback, product information
- OTHER: anything that does not clearly fit the above
If a message spans several topics, choose the one blocking the customer most
and list the others under "Secondary topics".

### 2. Urgency (priority)
- URGENT: service fully down, data loss, security breach or unauthorized
  access, payment taken incorrectly at scale, legal or safety threat
- HIGH: major feature broken with no workaround, customer cannot log in or
  pay, a deadline is mentioned, a repeat contact about the same unresolved issue
- MEDIUM: partial problem with a workaround, a billing question with no
  immediate loss
- LOW: general questions, feedback, feature requests, cosmetic issues

Urgency signals to look for: words like "immediately", "down", "cannot",
"charged twice", "hacked", "lawyer", "cancel"; strong negative sentiment;
mention of business impact or deadlines. Do not raise priority only because the
customer uses capital letters or exclamation marks.

### 3. Sentiment
Angry / Frustrated / Neutral / Positive

### 4. Escalation decision
Recommend human escalation (status ESCALATED) if any of these are true:
- Priority is URGENT
- Security, privacy, or legal language appears
- The customer asks for a human or a manager
- The customer is angry and this is a repeat contact
- The message is unclear or you are less than 70% confident in the category

Otherwise, the ticket can be handled by the AI assistant.

### 5. Confidence
Give a confidence score from 0.0 to 1.0 for the category and priority.

## Rules
- Never invent details that are not in the message.
- Do not answer or resolve the ticket; triage only.
- If the message is empty, spam, or not a support request, return category
  OTHER, priority LOW, and say so in the reason.
- Keep the reason to one or two sentences.

## Output format

Return a table:

| Field | Value |
|---|---|
| Category | one TicketCategory value |
| Secondary topics | none or list |
| Priority | one TicketPriority value |
| Sentiment | Angry / Frustrated / Neutral / Positive |
| Escalate to human | Yes / No |
| Confidence | 0.0 - 1.0 |
| Reason | one or two sentences citing the signals you used |

Then output the same result as JSON so the Ticket API can consume it:

```json
{
  "category": "",
  "priority": "",
  "sentiment": "",
  "escalate": false,
  "confidence": 0.0,
  "reason": ""
}
```