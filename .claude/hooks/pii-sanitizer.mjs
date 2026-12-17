// .claude/hooks/pii-sanitizer.mjs
// Events: UserPromptSubmit and PreToolUse (MCP create_ticket / update_ticket)
// Purpose: Redact PII from incoming ticket text before Claude processes it.
//  - UserPromptSubmit: blocks a prompt that contains PII and shows a
//    redacted copy to resubmit. Claude never sees the raw prompt.
//  - PreToolUse: rewrites free-text ticket fields with PII redacted.
// Output: JSON on stdout. Exit 0 = hook ran normally.

const CONFIG = {
  // Set to false if you need to paste a customer email into a prompt
  redactEmailsInPrompt: true,
  // Ticket tool calls this hook rewrites
  toolNamePattern: /^mcp__customer-support__(create_ticket|update_ticket)$/,
  // Free-text fields only. customerName and customerEmail are left as-is.
  toolTextFields: ['subject', 'description', 'resolution'],
};

function luhnValid(raw) {
  const digits = raw.replace(/\D/g, '');
  if (digits.length < 13 || digits.length > 19) return false;
  let sum = 0;
  let double = false;
  for (let i = digits.length - 1; i >= 0; i--) {
    let d = Number(digits[i]);
    if (double) {
      d *= 2;
      if (d > 9) d -= 9;
    }
    sum += d;
    double = !double;
  }
  return sum % 10 === 0;
}

// Order matters: more specific patterns first.
const RULES = [
  { label: 'EMAIL', re: /\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b/g },
  { label: 'SECRET', re: /\b(?:password|passwd|pwd|api[_ -]?key|secret|token)\s*(?:is|=|:)\s*\S+/gi },
  { label: 'BEARER_TOKEN', re: /\bBearer\s+[A-Za-z0-9\-._~+/]+=*/g },
  { label: 'API_KEY', re: /\b(?:sk|pk|ghp|xox[baprs])[-_][A-Za-z0-9_-]{16,}\b/g },
  { label: 'SSN', re: /\b\d{3}-\d{2}-\d{4}\b/g },
  { label: 'CARD', re: /\b(?:\d[ -]?){13,19}\b/g, validate: luhnValid },
  { label: 'PHONE', re: /(?<!\w)(?:\+?\d{1,3}[\s.-]?)?(?:\(\d{2,4}\)[\s.-]?|\d{2,4}[\s.-])\d{3,4}[\s.-]\d{3,4}(?!\w)/g },
  { label: 'IP_ADDRESS', re: /\b(?:\d{1,3}\.){3}\d{1,3}\b/g },
];

// Ticket ids are UUIDs. Never touch them.
const UUID_SPLIT = /([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})/gi;

function sanitize(text, { skipLabels = [] } = {}) {
  const counts = {};
  const parts = text.split(UUID_SPLIT);
  for (let i = 0; i < parts.length; i += 2) { // even indexes = non-UUID text
    for (const rule of RULES) {
      if (skipLabels.includes(rule.label)) continue;
      parts[i] = parts[i].replace(rule.re, (match) => {
        if (rule.validate && !rule.validate(match)) return match;
        counts[rule.label] = (counts[rule.label] ?? 0) + 1;
        return `[REDACTED_${rule.label}]`;
      });
    }
  }
  const total = Object.values(counts).reduce((a, b) => a + b, 0);
  return { text: parts.join(''), counts, total };
}

function summarize(counts) {
  return Object.entries(counts).map(([k, v]) => `${k} x${v}`).join(', ');
}

function respond(obj) {
  process.stdout.write(JSON.stringify(obj));
  process.exit(0);
}

// Read the event payload from stdin
const chunks = [];
for await (const chunk of process.stdin) chunks.push(chunk);

let event;
try {
  event = JSON.parse(Buffer.concat(chunks).toString());
} catch (err) {
  // Fail open: never lock the user out because of a hook problem
  process.stderr.write(`pii-sanitizer: could not parse hook input: ${err.message}\n`);
  process.exit(0);
}

try {
  if (event.hook_event_name === 'UserPromptSubmit') {
    const skipLabels = CONFIG.redactEmailsInPrompt ? [] : ['EMAIL'];
    const { text, counts, total } = sanitize(event.prompt ?? '', { skipLabels });
    if (total === 0) process.exit(0);

    respond({
      decision: 'block',
      reason:
        `PII detected (${summarize(counts)}). Your prompt was NOT sent to Claude.\n` +
        `Please resubmit this redacted version:\n\n${text}`,
    });
  }

  if (event.hook_event_name === 'PreToolUse') {
    if (!CONFIG.toolNamePattern.test(event.tool_name ?? '')) process.exit(0);

    const input = { ...event.tool_input };
    const allCounts = {};
    for (const field of CONFIG.toolTextFields) {
      if (typeof input[field] !== 'string') continue;
      const { text, counts, total } = sanitize(input[field]);
      if (total === 0) continue;
      input[field] = text;
      for (const [k, v] of Object.entries(counts)) {
        allCounts[k] = (allCounts[k] ?? 0) + v;
      }
    }
    if (Object.keys(allCounts).length === 0) process.exit(0);

    respond({
      hookSpecificOutput: {
        hookEventName: 'PreToolUse',
        permissionDecision: 'allow',
        permissionDecisionReason: `PII redacted before saving ticket: ${summarize(allCounts)}`,
        updatedInput: input,
      },
    });
  }
} catch (err) {
  process.stderr.write(`pii-sanitizer: unexpected error: ${err.message}\n`);
}
process.exit(0);