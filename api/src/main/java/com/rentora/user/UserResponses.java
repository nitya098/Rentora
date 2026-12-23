package com.rentora.user;

import com.rentora.config.AdminProperties;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Builds {@link UserResponse}: the account, whether it can open the admin panel, and its demo sandbox if any. */
@Component
public class UserResponses {

    private final AdminProperties admin;
    private final JdbcClient jdbc;

    public UserResponses(AdminProperties admin, JdbcClient jdbc) {
        this.admin = admin;
        this.jdbc = jdbc;
    }

    public UserResponse of(User user) {
        UserResponse.Demo demo = user.getSandboxId() == null ? null : jdbc.sql("""
                SELECT s.expires_at, s.tenant_user_id = ? AS tenant,
                       (SELECT o.display_name FROM users o
                         WHERE o.id = CASE WHEN s.tenant_user_id = ? THEN s.landlord_user_id ELSE s.tenant_user_id END)
                FROM demo_sandboxes s WHERE s.id = ?""")
                .params(user.getId(), user.getId(), user.getSandboxId())
                .query((rs, n) -> new UserResponse.Demo(
                        rs.getBoolean(2) ? "TENANT" : "LANDLORD", rs.getTimestamp(1).toInstant(), rs.getString(3)))
                .optional().orElse(null);
        // Sandbox accounts never get the admin panel, whatever the configuration says.
        boolean isAdmin = user.getSandboxId() == null && admin.isAdmin(user.getEmail());
        return UserResponse.from(user, isAdmin, demo);
    }
}
