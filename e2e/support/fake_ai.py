"""A stand-in for an OpenAI-compatible provider, for browser tests. Answers from the clauses it is sent."""
import json, os, re, time
from http.server import BaseHTTPRequestHandler, HTTPServer

LOG = os.path.join(os.environ.get("E2E_WORK_DIR", os.path.join(os.path.dirname(__file__), "..", ".run")), "ai-requests.log")
PORT = int(os.environ.get("FAKE_AI_PORT", "5600"))

def clause_with(user, needle):
    for m in re.finditer(r"\[C(\d+)\][^\n]*", user):
        if needle.lower() in m.group(0).lower():
            return int(m.group(1))
    return 1

class H(BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def do_POST(self):
        body = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        assert self.headers["Authorization"] == "Bearer fake-key"
        system, user = body["messages"][0]["content"], body["messages"][1]["content"]
        with open(LOG, "a") as f:
            f.write(json.dumps({"user": user}) + "\n")
        time.sleep(1.5)
        if "answer a tenant's or landlord's question" in system:
            c = clause_with(user, "notice")
            content = {"answered": True, "answer": "Yes, after giving one month's notice in writing. During the first 3 months (the lock-in) you would still owe rent for the rest of the lock-in.",
                       "citations": [c], "evidence": "giving one month's notice in writing"}
        else:
            rent, dep, lock, paint, notice = (clause_with(user, x) for x in ["monthly rent", "security deposit", "lock-in", "painting", "notice in writing"])
            content = {
                "summary": [
                    {"text": "You pay ₹15,000 rent by the 5th of each month.", "citations": [rent], "evidence": "a monthly rent of Rs. 15,000/-"},
                    {"text": "The deposit is ₹60,000, refunded within 15 days of moving out after deductions.", "citations": [dep], "evidence": "refunded within 15 days of vacating"},
                    {"text": "You can't leave in the first 3 months without paying rent for the rest of that time.", "citations": [lock], "evidence": "lock-in period of 3 months"},
                    {"text": "Painting is charged to you when you move out.", "citations": [paint], "evidence": "bear the cost of painting"}],
                "terms": [
                    {"key": "MONTHLY_RENT", "value": 15000, "summary": "Rent is ₹15,000 a month.", "citations": [rent], "evidence": "a monthly rent of Rs. 15,000/-"},
                    {"key": "SECURITY_DEPOSIT", "value": 60000, "summary": "The deposit is ₹60,000.", "citations": [dep], "evidence": "security deposit of Rs. 60,000/-"},
                    {"key": "LOCK_IN", "value": 3, "summary": "Neither side can end it in the first 3 months.", "citations": [lock], "evidence": "lock-in period of 3 months"},
                    {"key": "RENT_ESCALATION", "value": 8, "summary": "Rent rises 8% a year.", "citations": [rent], "evidence": "rent shall increase by 8% every year"}],
                "watchOuts": [
                    {"code": "LOCK_IN_PENALTY", "title": "Leaving early costs money", "explanation": "Leave during the first 3 months and you still pay rent for the rest of them.",
                     "severity": "CAUTION", "citations": [lock], "evidence": "shall pay the rent for the remaining lock-in period"},
                    {"code": "MOVE_OUT_CHARGES", "title": "Painting at move-out", "explanation": "Painting is deducted from the deposit whatever the condition.",
                     "severity": "CAUTION", "citations": [paint], "evidence": "bear the cost of painting"}],
                "notes": ["The agreement doesn't say whether pets are allowed."]}
        reply = {"model": "fake-gemini-1", "choices": [{"message": {"role": "assistant", "content": json.dumps(content)}, "finish_reason": "stop"}],
                 "usage": {"prompt_tokens": len(user) // 4, "completion_tokens": 300}}
        out = json.dumps(reply).encode()
        self.send_response(200); self.send_header("Content-Type", "application/json"); self.send_header("Content-Length", str(len(out))); self.end_headers()
        self.wfile.write(out)

os.makedirs(os.path.dirname(LOG), exist_ok=True)
HTTPServer(("127.0.0.1", PORT), H).serve_forever()
