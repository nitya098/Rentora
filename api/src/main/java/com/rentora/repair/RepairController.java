package com.rentora.repair;

import com.rentora.common.web.CurrentUser;
import com.rentora.repair.RepairViews.MessageRequest;
import com.rentora.repair.RepairViews.RaiseRequest;
import com.rentora.repair.RepairViews.ResolveRequest;
import com.rentora.repair.RepairViews.TicketDetail;
import com.rentora.repair.RepairViews.TicketList;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/tenancies/{tenancyId}/repairs")
public class RepairController {

    private final RepairService repairs;

    public RepairController(RepairService repairs) {
        this.repairs = repairs;
    }

    @GetMapping
    public TicketList list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId) {
        return repairs.list(tenancyId, CurrentUser.id(jwt));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TicketDetail raise(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @Valid @RequestBody RaiseRequest request) {
        return repairs.raise(tenancyId, CurrentUser.id(jwt), request);
    }

    @GetMapping("/{ticketId}")
    public TicketDetail get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId, @PathVariable UUID ticketId) {
        return repairs.get(tenancyId, ticketId, CurrentUser.id(jwt));
    }

    @PostMapping("/{ticketId}/comments")
    public TicketDetail comment(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId, @PathVariable UUID ticketId,
            @Valid @RequestBody MessageRequest request) {
        return repairs.comment(tenancyId, ticketId, CurrentUser.id(jwt), request.message());
    }

    @PostMapping(path = "/{ticketId}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public TicketDetail photo(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId, @PathVariable UUID ticketId,
            @RequestParam("file") MultipartFile file) {
        return repairs.addPhoto(tenancyId, ticketId, CurrentUser.id(jwt), file);
    }

    @PostMapping("/{ticketId}/acknowledge")
    public TicketDetail acknowledge(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @PathVariable UUID ticketId, @Valid @RequestBody MessageRequest request) {
        return repairs.acknowledge(tenancyId, ticketId, CurrentUser.id(jwt), request.message());
    }

    @PostMapping("/{ticketId}/start")
    public TicketDetail start(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId, @PathVariable UUID ticketId,
            @Valid @RequestBody MessageRequest request) {
        return repairs.start(tenancyId, ticketId, CurrentUser.id(jwt), request.message());
    }

    @PostMapping("/{ticketId}/resolve")
    public TicketDetail resolve(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId, @PathVariable UUID ticketId,
            @Valid @RequestBody ResolveRequest request) {
        return repairs.resolve(tenancyId, ticketId, CurrentUser.id(jwt), request);
    }

    @PostMapping("/{ticketId}/close")
    public TicketDetail close(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId, @PathVariable UUID ticketId,
            @Valid @RequestBody MessageRequest request) {
        return repairs.close(tenancyId, ticketId, CurrentUser.id(jwt), request.message());
    }

    @PostMapping("/{ticketId}/reopen")
    public TicketDetail reopen(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId, @PathVariable UUID ticketId,
            @Valid @RequestBody MessageRequest request) {
        return repairs.reopen(tenancyId, ticketId, CurrentUser.id(jwt), request.message());
    }

    @PostMapping("/{ticketId}/cancel")
    public TicketDetail cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId, @PathVariable UUID ticketId,
            @Valid @RequestBody MessageRequest request) {
        return repairs.cancel(tenancyId, ticketId, CurrentUser.id(jwt), request.message());
    }
}
