// .claude/hooks/audit-log.mjs
// Events: Stop and SubagentStop
// Purpose: Append one audit entry per AI response to .claude/audit-log.jsonl
//          with timestamp, ticket ID(s) and confidence score.
// Runs: async: true, in the background, never blocks the response.
import { appendFileSync, mkdirSync, readFileSync, existsSync } from 'fs';
import { createHash } from 'crypto';
import { join } from 'path';

const CONFIG = {
  logFile: 'audit-log.jsonl',
  // Responses can contain customer data, so the text is NOT stored by default.
  // A length and a SHA-256 hash are logged instead. Set true to add a preview.
  includePreview: false,
  previewChars: 200,
};

const chunks = [];
for await (const chunk of process.stdin) chunks.push(chunk);

let event;
try {
  event = JSON.parse(Buffer.concat(chunks).toString());
} catch (err) {
  process.stderr.write(`audit-log: could not parse hook input: ${err.message}\n`);
  process.exit(0);
}

// Fallback: read the last assistant text message from the transcript (JSONL)
function lastAssistantText(path) {
  if (!path || !existsSync(path)) return '';
  const lines = readFileSync(path, 'utf8').split('\n').filter(Boolean);
  for (let i = lines.length - 1; i >= 0; i--) {
    let row;
    try { row = JSON.parse(lines[i]); } catch { continue; }
    const msg = row.message ?? row;
    if ((row.type ?? msg.role) !== 'assistant') continue;
    const content = msg.content;
    const text =
      typeof content === 'string'
        ? content
        : Array.isArray(content)
          ? content.filter((b) => b?.type === 'text').map((b) => b.text).join('\n')
          : '';
    if (text.trim()) return text;
  }
  return '';
}

function findConfidence(text) {
  const patterns = [
    /"confidence"\s*:\s*([01](?:\.\d+)?)/gi,
    /\bconfidence\b[^0-9\n]{0,12}([01](?:\.\d+)?)/gi,
  ];
  for (const p of patterns) {
    const all = [...text.matchAll(p)];
    if (all.length) {
      const v = Number(all[all.length - 1][1]); // use the last value mentioned
      if (v >= 0 && v <= 1) return v;
    }
  }
  return null;
}

const UUID_RE = /\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\b/gi;

try {
  const text =
    typeof event.last_assistant_message === 'string' && event.last_assistant_message.trim()
      ? event.last_assistant_message
      : lastAssistantText(event.agent_transcript_path ?? event.transcript_path);

  if (!text.trim()) process.exit(0); // nothing to log (for example, tool-only turn)

  const ticketIds = [...new Set(text.match(UUID_RE) ?? [])].map((s) => s.toLowerCase());
  const entry = {
    timestamp: new Date().toISOString(),
    event: event.hook_event_name ?? 'unknown',
    agent: event.agent_type ?? 'main',
    session_id: event.session_id ?? '',
    ticket_id: ticketIds[0] ?? null,
    ticket_ids: ticketIds,
    confidence: findConfidence(text),
    response_chars: text.length,
    response_sha256: createHash('sha256').update(text).digest('hex'),
  };
  if (CONFIG.includePreview) {
    entry.response_preview = text.slice(0, CONFIG.previewChars);
  }

  const projectDir = process.env.CLAUDE_PROJECT_DIR ?? process.cwd();
  const dir = join(projectDir, '.claude');
  mkdirSync(dir, { recursive: true });
  appendFileSync(join(dir, CONFIG.logFile), JSON.stringify(entry) + '\n', 'utf8');
} catch (err) {
  process.stderr.write(`audit-log: could not write log: ${err.message}\n`);
}
process.exit(0);