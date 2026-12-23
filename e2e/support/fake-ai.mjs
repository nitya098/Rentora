// A stand-in for an OpenAI-compatible provider, for the browser tests. Answers from the clauses it is sent, after a
// short pause like a real model, and logs each request so specs can check what left Rentora.
import fs from "node:fs";
import http from "node:http";
import path from "node:path";
import { workDir } from "./work-dir.mjs";

const LOG = path.join(workDir(), "ai-requests.log");
const PORT = Number(process.env.FAKE_AI_PORT ?? 5600);
fs.mkdirSync(path.dirname(LOG), { recursive: true });

/** The number of the first clause line ("[C3] …") that mentions `needle`, or 1. */
function clauseWith(user, needle) {
  for (const m of user.matchAll(/\[C(\d+)\][^\n]*/g)) {
    if (m[0].toLowerCase().includes(needle.toLowerCase())) return Number(m[1]);
  }
  return 1;
}

function answer(system, user) {
  if (system.includes("answer a tenant's or landlord's question")) {
    return {
      answered: true,
      answer: "Yes, after giving one month's notice in writing. During the first 3 months (the lock-in) you would still owe rent for the rest of the lock-in.",
      citations: [clauseWith(user, "notice")],
      evidence: "giving one month's notice in writing",
    };
  }
  const [rent, dep, lock, paint] = ["monthly rent", "security deposit", "lock-in", "painting"].map((x) => clauseWith(user, x));
  return {
    summary: [
      { text: "You pay ₹15,000 rent by the 5th of each month.", citations: [rent], evidence: "a monthly rent of Rs. 15,000/-" },
      { text: "The deposit is ₹60,000, refunded within 15 days of moving out after deductions.", citations: [dep], evidence: "refunded within 15 days of vacating" },
      { text: "You can't leave in the first 3 months without paying rent for the rest of that time.", citations: [lock], evidence: "lock-in period of 3 months" },
      { text: "Painting is charged to you when you move out.", citations: [paint], evidence: "bear the cost of painting" },
    ],
    terms: [
      { key: "MONTHLY_RENT", value: 15000, summary: "Rent is ₹15,000 a month.", citations: [rent], evidence: "a monthly rent of Rs. 15,000/-" },
      { key: "SECURITY_DEPOSIT", value: 60000, summary: "The deposit is ₹60,000.", citations: [dep], evidence: "security deposit of Rs. 60,000/-" },
      { key: "LOCK_IN", value: 3, summary: "Neither side can end it in the first 3 months.", citations: [lock], evidence: "lock-in period of 3 months" },
      { key: "RENT_ESCALATION", value: 8, summary: "Rent rises 8% a year.", citations: [rent], evidence: "rent shall increase by 8% every year" },
    ],
    watchOuts: [
      { code: "LOCK_IN_PENALTY", title: "Leaving early costs money", explanation: "Leave during the first 3 months and you still pay rent for the rest of them.",
        severity: "CAUTION", citations: [lock], evidence: "shall pay the rent for the remaining lock-in period" },
      { code: "MOVE_OUT_CHARGES", title: "Painting at move-out", explanation: "Painting is deducted from the deposit whatever the condition.",
        severity: "CAUTION", citations: [paint], evidence: "bear the cost of painting" },
    ],
    notes: ["The agreement doesn't say whether pets are allowed."],
  };
}

http
  .createServer((req, res) => {
    let raw = "";
    req.setEncoding("utf8");
    req.on("data", (c) => (raw += c));
    req.on("end", () => {
      if (req.method !== "POST" || req.headers.authorization !== "Bearer fake-key") {
        res.writeHead(401).end();
        return;
      }
      const body = JSON.parse(raw);
      const [system, user] = [body.messages[0].content, body.messages[1].content];
      fs.appendFileSync(LOG, JSON.stringify({ user }) + "\n");
      setTimeout(() => {
        const reply = JSON.stringify({
          model: "fake-gemini-1",
          choices: [{ message: { role: "assistant", content: JSON.stringify(answer(system, user)) }, finish_reason: "stop" }],
          usage: { prompt_tokens: Math.floor(user.length / 4), completion_tokens: 300 },
        });
        res.writeHead(200, { "Content-Type": "application/json", "Content-Length": Buffer.byteLength(reply) }).end(reply);
      }, 1500);
    });
  })
  .listen(PORT, "127.0.0.1", () => console.log(`stand-in AI provider on 127.0.0.1:${PORT}, writing ${LOG}`));
