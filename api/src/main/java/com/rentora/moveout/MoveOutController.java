package com.rentora.moveout;

import com.rentora.common.web.CurrentUser;
import com.rentora.moveout.MoveOutViews.MoveOutOverview;
import com.rentora.moveout.MoveOutViews.NoticeRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tenancies/{tenancyId}")
public class MoveOutController {

    private final MoveOutService moveOut;

    public MoveOutController(MoveOutService moveOut) {
        this.moveOut = moveOut;
    }

    @GetMapping("/move-out")
    public MoveOutOverview overview(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId) {
        return moveOut.overview(tenancyId, CurrentUser.id(jwt));
    }

    @PostMapping("/notice")
    @ResponseStatus(HttpStatus.CREATED)
    public MoveOutOverview giveNotice(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @Valid @RequestBody NoticeRequest request) {
        return moveOut.giveNotice(tenancyId, CurrentUser.id(jwt), request);
    }

    @PostMapping("/notice/withdraw")
    public MoveOutOverview withdraw(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId) {
        return moveOut.withdrawNotice(tenancyId, CurrentUser.id(jwt));
    }
}
