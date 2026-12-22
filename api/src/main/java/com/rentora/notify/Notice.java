package com.rentora.notify;

import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One message to one person: an email (unless they turned this category off) and, if they have an account, an
 * in-app notification.
 *
 * @param link absolute web link the message points to, or null
 * @param inApp whether to also show it in the app (not for login codes)
 * @param sensitive the body holds a secret (a login code, an invite link): it is cleared once sent
 */
public record Notice(String email, Category category, String subject, String body, String link, boolean inApp, boolean sensitive) {

    private static final Pattern URL = Pattern.compile("https?://\\S+");
    private static final Pattern TENANCY = Pattern.compile("/app/tenancies/([0-9a-f-]{36})");

    /** A normal notification; the link is the last URL in the body. */
    public static Notice of(String email, Category category, String subject, String body) {
        String link = null;
        Matcher m = URL.matcher(body);
        while (m.find()) {
            link = m.group();
        }
        return new Notice(email, category, subject, body, link, true, false);
    }

    /** The tenancy the link points into, if any. */
    UUID tenancyId() {
        if (link == null) {
            return null;
        }
        Matcher m = TENANCY.matcher(link);
        return m.find() ? UUID.fromString(m.group(1)) : null;
    }

    /** The first paragraph after the greeting, on one line: what the in-app list shows. */
    String summary() {
        String text = body.strip();
        if (text.startsWith("Hi ")) {
            int end = text.indexOf("\n\n");
            text = end < 0 ? "" : text.substring(end + 2).strip();
        }
        int paragraph = text.indexOf("\n\n");
        String first = (paragraph < 0 ? text : text.substring(0, paragraph)).replaceAll("\\s+", " ").strip();
        first = URL.matcher(first).replaceAll("").strip();
        return first.length() > 280 ? first.substring(0, 277) + "…" : first;
    }
}
