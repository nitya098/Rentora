package com.rentora.notify;

import com.rentora.common.web.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/v1")
public class NotificationController {

    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    public record NotificationView(UUID id, Category category, String title, String body, @Nullable String link, @Nullable UUID tenancyId,
            Instant createdAt, boolean read) {}

    public record NotificationPage(List<NotificationView> notifications, long unread, boolean more) {}

    public record UnreadCount(long unread) {}

    public record Preference(Category category, String label, boolean email, boolean optional) {}

    public record PreferenceUpdate(@NotNull Category category, boolean email) {}

    @GetMapping("/notifications")
    public NotificationPage list(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) Instant before,
            @RequestParam(defaultValue = "false") boolean unreadOnly) {
        return notifications.list(CurrentUser.id(jwt), before, unreadOnly);
    }

    @GetMapping("/notifications/unread-count")
    public UnreadCount unread(@AuthenticationPrincipal Jwt jwt) {
        return new UnreadCount(notifications.unread(CurrentUser.id(jwt)));
    }

    @PostMapping("/notifications/{id}/read")
    public UnreadCount read(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return new UnreadCount(notifications.markRead(CurrentUser.id(jwt), id));
    }

    @PostMapping("/notifications/read-all")
    public UnreadCount readAll(@AuthenticationPrincipal Jwt jwt) {
        return new UnreadCount(notifications.markAllRead(CurrentUser.id(jwt)));
    }

    @GetMapping("/me/notification-preferences")
    public List<Preference> preferences(@AuthenticationPrincipal Jwt jwt) {
        return notifications.preferences(CurrentUser.id(jwt));
    }

    @PutMapping("/me/notification-preferences")
    public List<Preference> update(@AuthenticationPrincipal Jwt jwt, @RequestBody List<@Valid PreferenceUpdate> updates) {
        return notifications.updatePreferences(CurrentUser.id(jwt), updates);
    }
}
