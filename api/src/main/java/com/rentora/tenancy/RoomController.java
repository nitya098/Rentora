package com.rentora.tenancy;

import com.rentora.common.web.CurrentUser;
import com.rentora.tenancy.TenancyRequests.ItemRequest;
import com.rentora.tenancy.TenancyRequests.RenameRoomRequest;
import com.rentora.tenancy.TenancyRequests.RoomRequest;
import com.rentora.tenancy.TenancyViews.RoomView;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tenancies/{tenancyId}/rooms")
public class RoomController {

    private final RoomService service;

    public RoomController(RoomService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RoomView addRoom(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @Valid @RequestBody RoomRequest request) {
        return service.addRoom(tenancyId, CurrentUser.id(jwt), request);
    }

    @PatchMapping("/{roomId}")
    public RoomView renameRoom(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @PathVariable UUID roomId, @Valid @RequestBody RenameRoomRequest request) {
        return service.renameRoom(tenancyId, CurrentUser.id(jwt), roomId, request.name());
    }

    @DeleteMapping("/{roomId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteRoom(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId, @PathVariable UUID roomId) {
        service.deleteRoom(tenancyId, CurrentUser.id(jwt), roomId);
    }

    @PostMapping("/{roomId}/items")
    @ResponseStatus(HttpStatus.CREATED)
    public RoomView addItem(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @PathVariable UUID roomId, @Valid @RequestBody ItemRequest request) {
        return service.addItem(tenancyId, CurrentUser.id(jwt), roomId, request);
    }

    @PutMapping("/{roomId}/items/{itemId}")
    public RoomView updateItem(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @PathVariable UUID roomId, @PathVariable UUID itemId, @Valid @RequestBody ItemRequest request) {
        return service.updateItem(tenancyId, CurrentUser.id(jwt), roomId, itemId, request);
    }

    @DeleteMapping("/{roomId}/items/{itemId}")
    public RoomView deleteItem(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @PathVariable UUID roomId, @PathVariable UUID itemId) {
        return service.deleteItem(tenancyId, CurrentUser.id(jwt), roomId, itemId);
    }
}
