package com.rentora.tenancy;

import com.rentora.common.web.ApiException;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * The single place that answers "may this user touch this tenancy?". Every tenancy, room and invite
 * endpoint goes through it.
 *
 * <p>Non-members get 404, not 403, so IDs can't be probed to learn which tenancies exist.
 */
@Component
public class TenancyAccess {

    private final TenancyRepository tenancies;

    public TenancyAccess(TenancyRepository tenancies) {
        this.tenancies = tenancies;
    }

    public Tenancy requireMember(UUID tenancyId, UUID userId) {
        Tenancy tenancy = tenancies.findById(tenancyId).orElseThrow(TenancyAccess::notFound);
        if (tenancy.member(userId).isEmpty()) {
            throw notFound();
        }
        return tenancy;
    }

    public static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "Tenancy not found", "We couldn't find that tenancy.");
    }
}
