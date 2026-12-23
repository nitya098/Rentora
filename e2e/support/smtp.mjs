// Catches the app's emails (login codes, invites, notices) and appends each as a JSON line for the specs to read:
// {"to": ["asha@example.com"], "body": "<the raw message>"}. A minimal SMTP server, enough for Jakarta Mail.
import fs from "node:fs";
import net from "node:net";
import path from "node:path";
import { workDir } from "./work-dir.mjs";

const LOG = path.join(workDir(), "mail.log");
const PORT = Number(process.env.SMTP_PORT ?? 1025);
fs.mkdirSync(path.dirname(LOG), { recursive: true });

net
  .createServer((socket) => {
    let buffer = "";
    let to = [];
    let data = null; // the message's lines while in DATA
    const reply = (line) => socket.write(line + "\r\n");
    reply("220 localhost Rentora test mail catcher");

    socket.on("data", (chunk) => {
      buffer += chunk.toString("utf8");
      let end;
      while ((end = buffer.indexOf("\r\n")) >= 0) {
        const line = buffer.slice(0, end);
        buffer = buffer.slice(end + 2);
        if (data) {
          if (line === ".") {
            fs.appendFileSync(LOG, JSON.stringify({ to, body: data.join("\r\n") + "\r\n" }) + "\n");
            data = null;
            to = [];
            reply("250 OK");
          } else {
            data.push(line.startsWith("..") ? line.slice(1) : line); // undo dot-stuffing
          }
          continue;
        }
        const verb = line.slice(0, 4).toUpperCase();
        if (verb === "EHLO") reply("250-localhost\r\n250-8BITMIME\r\n250 SMTPUTF8");
        else if (verb === "HELO") reply("250 localhost");
        else if (verb === "MAIL") reply("250 OK");
        else if (verb === "RCPT") {
          to.push(line.slice(line.indexOf(":") + 1).trim().replace(/^<|>.*$/g, ""));
          reply("250 OK");
        } else if (verb === "DATA") {
          data = [];
          reply("354 End data with <CR><LF>.<CR><LF>");
        } else if (verb === "RSET") {
          to = [];
          reply("250 OK");
        } else if (verb === "NOOP") reply("250 OK");
        else if (verb === "QUIT") {
          reply("221 Bye");
          socket.end();
        } else reply("502 Command not implemented");
      }
    });
    socket.on("error", () => undefined);
  })
  .listen(PORT, "127.0.0.1", () => console.log(`mail catcher on 127.0.0.1:${PORT}, writing ${LOG}`));
