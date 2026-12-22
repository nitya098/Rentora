package com.rentora.notify;

import com.rentora.common.web.ApiException;
import com.rentora.notify.NotificationController.NotificationPage;
import com.rentora.notify.NotificationController.NotificationView;
import com.rentora.notify.NotificationController.Preference;
import com.rentora.notify.NotificationController.PreferenceUpdate;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A person's in-app notifications and email preferences. Everything is scoped to the signed-in user. */
@Service
public class NotificationService {

    static final int PAGE = 30;

    private final JdbcClient jdbc;
    private final Clock clock;

    public NotificationService(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public NotificationPage list(UUID userId, Instant before, boolean unreadOnly) {
        List<NotificationView> rows = jdbc.sql("""
                SELECT id, category, title, body, link, tenancy_id, created_at, read_at IS NOT NULL FROM notifications
                WHERE user_id = ? AND created_at < ? AND (NOT ? OR read_at IS NULL)
                ORDER BY created_at DESC, id LIMIT ?""")
                .params(userId, Timestamp.from(before == null ? clock.instant().plusSeconds(1) : before), unreadOnly, PAGE + 1)
                .query((rs, n) -> new NotificationView(rs.getObject(1, UUID.class), Category.valueOf(rs.getString(2)), rs.getString(3),
                        rs.getString(4), rs.getString(5), rs.getObject(6, UUID.class), rs.getTimestamp(7).toInstant(), rs.getBoolean(8)))
                .list();
        boolean more = rows.size() > PAGE;
        return new NotificationPage(more ? rows.subList(0, PAGE) : rows, unread(userId), more);
    }

    public long unread(UUID userId) {
        return jdbc.sql("SELECT count(*) FROM notifications WHERE user_id = ? AND read_at IS NULL").param(userId).query(Long.class).single();
    }

    @Transactional
    public long markRead(UUID userId, UUID id) {
        int found = jdbc.sql("UPDATE notifications SET read_at = coalesce(read_at, ?) WHERE id = ? AND user_id = ?")
                .params(Timestamp.from(clock.instant()), id, userId).update();
        if (found == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Not found", "We couldn't find that notification.");
        }
        return unread(userId);
    }

    @Transactional
    public long markAllRead(UUID userId) {
        jdbc.sql("UPDATE notifications SET read_at = ? WHERE user_id = ? AND read_at IS NULL")
                .params(Timestamp.from(clock.instant()), userId).update();
        return 0;
    }

    @Transactional(readOnly = true)
    public List<Preference> preferences(UUID userId) {
        Map<String, Boolean> saved = jdbc.sql("SELECT category, email_enabled FROM notification_preferences WHERE user_id = ?")
                .param(userId).query((rs, n) -> Map.entry(rs.getString(1), rs.getBoolean(2))).list().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        return Arrays.stream(Category.values())
                .map(c -> new Preference(c, c.label(), !c.optional() || saved.getOrDefault(c.name(), true), c.optional()))
                .toList();
    }

    @Transactional
    public List<Preference> updatePreferences(UUID userId, List<PreferenceUpdate> updates) {
        for (PreferenceUpdate u : updates) {
            if (!u.category().optional()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Can't turn off",
                        "Account emails (login codes and invitations) can't be turned off.");
            }
            jdbc.sql("""
                    INSERT INTO notification_preferences (user_id, category, email_enabled) VALUES (?, ?, ?)
                    ON CONFLICT (user_id, category) DO UPDATE SET email_enabled = EXCLUDED.email_enabled""")
                    .params(userId, u.category().name(), u.email()).update();
        }
        return preferences(userId);
    }
}
