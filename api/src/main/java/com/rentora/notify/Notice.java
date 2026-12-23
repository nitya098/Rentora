package com.rentora.notify;

import com.rentora.common.web.WebLinks;
import java.util.UUID;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * One message to one person: an email (unless they turned this category off) and, if they have an account, an
 * in-app notification.
 *
 * @param link absolute web link the message points to (from {@link WebLinks}), or null
 * @param inApp whether to also show it in the app (not for login codes)
 * @param sensitive the body holds a secret (a login code, an invite link): it is cleared once sent
 */
public record Notice(String email, Category category, String subject, String body, @Nullable String link, boolean inApp,
        boolean sensitive) {

    private static final Pattern URL = Pattern.compile("https?://\\S+");

    /** A normal notification, shown in the app too, opening {@code link}. */
    public static Notice of(String email, Category category, String subject, String body, @Nullable String link) {
        return new Notice(email, category, subject, body, link, true, false);
    }

    /** The tenancy the link points into, if any. */
    @Nullable UUID tenancyId() {
        return WebLinks.tenancyIdIn(link);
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
