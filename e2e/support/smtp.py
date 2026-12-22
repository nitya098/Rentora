"""Catches the app's emails (login codes, invites, notices) and appends each as a JSON line for the specs to read."""
import asyncio, json, os
from aiosmtpd.controller import Controller

LOG = os.path.join(os.environ.get("E2E_WORK_DIR", os.path.join(os.path.dirname(__file__), "..", ".run")), "mail.log")
PORT = int(os.environ.get("SMTP_PORT", "1025"))

class H:
    async def handle_DATA(self, server, session, envelope):
        with open(LOG, "a") as f:
            f.write(json.dumps({"to": envelope.rcpt_tos, "body": envelope.content.decode("utf8", "replace")}) + "\n")
        return "250 OK"

os.makedirs(os.path.dirname(LOG), exist_ok=True)
c = Controller(H(), hostname="127.0.0.1", port=PORT)
c.start()
asyncio.get_event_loop().run_forever()
