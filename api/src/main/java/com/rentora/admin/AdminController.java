package com.rentora.admin;

import com.rentora.admin.AdminViews.ActionRow;
import com.rentora.admin.AdminViews.Overview;
import com.rentora.admin.AdminViews.SuspendRequest;
import com.rentora.admin.AdminViews.SystemStatus;
import com.rentora.admin.AdminViews.UserPage;
import com.rentora.admin.AdminViews.UserRow;
import com.rentora.common.web.CurrentUser;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    private final AdminService admin;

    public AdminController(AdminService admin) {
        this.admin = admin;
    }

    @GetMapping("/overview")
    public Overview overview(@AuthenticationPrincipal Jwt jwt) {
        return admin.overview(CurrentUser.id(jwt));
    }

    @GetMapping("/system")
    public SystemStatus system(@AuthenticationPrincipal Jwt jwt) {
        return admin.system(CurrentUser.id(jwt));
    }

    @GetMapping("/users")
    public UserPage users(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "25") int size) {
        return admin.users(CurrentUser.id(jwt), query, page, size);
    }

    @PostMapping("/users/{userId}/suspend")
    public UserRow suspend(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID userId, @Valid @RequestBody SuspendRequest request) {
        return admin.suspend(CurrentUser.id(jwt), userId, request.reason());
    }

    @PostMapping("/users/{userId}/restore")
    public UserRow restore(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID userId) {
        return admin.restore(CurrentUser.id(jwt), userId);
    }

    @GetMapping("/actions")
    public List<ActionRow> actions(@AuthenticationPrincipal Jwt jwt) {
        return admin.actions(CurrentUser.id(jwt));
    }
}
