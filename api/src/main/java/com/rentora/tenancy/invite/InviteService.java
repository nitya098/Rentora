package com.rentora.tenancy.invite;

import com.rentora.audit.AuditLog;
import com.rentora.common.security.Hashing;
import com.rentora.common.web.ApiException;
import com.rentora.config.RentoraProperties;
import com.rentora.demo.Sandboxes;
import com.rentora.tenancy.Tenancy;
import com.rentora.tenancy.TenancyAccess;
import com.rentora.tenancy.TenancyMapper;
import com.rentora.tenancy.TenancyRepository;
import com.rentora.tenancy.TenancyRequests.InviteRequest;
import com.rentora.tenancy.TenancyRole;
import com.rentora.tenancy.TenancyViews.AcceptedInvite;
import com.rentora.tenancy.TenancyViews.CreatedInvite;
import com.rentora.tenancy.TenancyViews.InvitePreview;
import com.rentora.user.User;
import com.rentora.user.UserRepository;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Invite links let the other side join a tenancy. The raw token appears once (in the link) and is stored
 * only as a hash, so a database leak can't be turned into working links.
 */
@Service
public class InviteService {

    private static final Logger log = LoggerFactory.getLogger(InviteService.class);
    static final Duration VALIDITY = Duration.ofDays(7);

    private final TenancyInviteRepository invites;
    private final TenancyRepository tenancies;
    private final TenancyAccess access;
    private final UserRepository users;
    private final InviteMailer mailer;
    private final AuditLog audit;
    private final RentoraProperties properties;
    private final Clock clock;
    private final Sandboxes sandboxes;
    private final SecureRandom random = new SecureRandom();

    public InviteService(TenancyInviteRepository invites, TenancyRepository tenancies, TenancyAccess access,
            UserRepository users, InviteMailer mailer, AuditLog audit, RentoraProperties properties, Clock clock,
            Sandboxes sandboxes) {
        this.sandboxes = sandboxes;
        this.invites = invites;
        this.tenancies = tenancies;
        this.access = access;
        this.users = users;
        this.mailer = mailer;
        this.audit = audit;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public CreatedInvite create(UUID tenancyId, UUID userId, InviteRequest request) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        tenancy.requireEditable();
        if (sandboxes.isSandboxTenancy(tenancyId)) {
            // An invite would reach a real person, by email or by a shared link. The demo has both sides already.
            throw new ApiException(HttpStatus.CONFLICT, "Not in the demo",
                    "Invites are switched off in the demo: both sides of the demo tenancy already exist. Use "
                            + "\"Switch\" in the demo bar to see the other side.");
        }
        if (request.role() == TenancyRole.LANDLORD && tenancy.hasRole(TenancyRole.LANDLORD)) {
            throw new ApiException(HttpStatus.CONFLICT, "Landlord already set", "This tenancy already has a landlord.");
        }
        String email = request.email() == null || request.email().isBlank() ? null : User.normalizeEmail(request.email());
        if (email != null) {
            boolean alreadyMember = users.findByEmail(email)
                    .map(u -> tenancy.member(u.getId()).isPresent())
                    .orElse(false);
            if (alreadyMember) {
                throw new ApiException(HttpStatus.CONFLICT, "Already a member", "That person is already part of this tenancy.");
            }
        }

        Instant now = clock.instant();
        String token = newToken();
        TenancyInvite invite = invites.save(new TenancyInvite(
                tenancyId, request.role(), email, Hashing.sha256Hex(token), userId, now, now.plus(VALIDITY)));

        String inviter = TenancyMapper.displayName(users.findById(userId).orElse(null));
        boolean emailed = false;
        if (email != null) {
            try {
                mailer.sendInvite(email, inviter, tenancy.getProperty().getNickname(), request.role(), link(token));
                emailed = true;
            } catch (MailException e) {
                // The link is still returned for sharing by hand, so a mail outage doesn't block the invite.
                log.warn("Could not email invite {}", invite.getId(), e);
            }
        }
        audit.record(tenancyId, userId, "INVITE_CREATED", "%s invited %s to join as %s"
                .formatted(inviter, email != null ? email : "someone (by link)", request.role().label()));
        return new CreatedInvite(invite.getId(), invite.getRole(), email, token, invite.getExpiresAt(), emailed);
    }

    @Transactional
    public void revoke(UUID tenancyId, UUID userId, UUID inviteId) {
        access.requireMember(tenancyId, userId);
        TenancyInvite invite = invites.findById(inviteId)
                .filter(i -> i.getTenancyId().equals(tenancyId))
                .orElseThrow(InviteService::invalidLink);
        if (invite.isPending(clock.instant())) {
            invite.revoke(clock.instant());
            audit.record(tenancyId, userId, "INVITE_REVOKED", "%s cancelled an invite for the %s".formatted(
                    TenancyMapper.displayName(users.findById(userId).orElse(null)), invite.getRole().label()));
        }
    }

    @Transactional(readOnly = true)
    public InvitePreview preview(String token) {
        TenancyInvite invite = invites.findByTokenHash(Hashing.sha256Hex(token))
                .filter(i -> i.isPending(clock.instant()))
                .orElseThrow(InviteService::invalidLink);
        Tenancy tenancy = tenancies.findById(invite.getTenancyId()).orElseThrow(InviteService::invalidLink);
        if (!tenancy.getStatus().isEditable()) {
            throw invalidLink();
        }
        return new InvitePreview(
                tenancy.getProperty().getNickname(),
                tenancy.getProperty().getCity(),
                invite.getRole(),
                TenancyMapper.displayName(users.findById(invite.getCreatedBy()).orElse(null)),
                tenancy.terms().monthlyRentPaise(),
                tenancy.terms().securityDepositPaise(),
                tenancy.terms().startDate(),
                invite.getEmail() != null,
                invite.getExpiresAt());
    }

    @Transactional
    public AcceptedInvite accept(String token, UUID userId) {
        Instant now = clock.instant();
        TenancyInvite invite = invites.findByTokenHashForUpdate(Hashing.sha256Hex(token))
                .filter(i -> i.isPending(now))
                .orElseThrow(InviteService::invalidLink);
        User user = users.findById(userId).orElseThrow(InviteService::invalidLink);
        if (invite.getEmail() != null && !invite.getEmail().equals(user.getEmail())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Different email",
                    "This invite was sent to " + mask(invite.getEmail()) + ". Log in with that email address to accept it.");
        }
        Tenancy tenancy = tenancies.findById(invite.getTenancyId()).orElseThrow(InviteService::invalidLink);
        if (!sandboxes.sameWorld(userId, tenancy.getId())) {
            // A demo account can't join a real tenancy, nor a real account a demo one (also enforced in the
            // database). Answer as for any invalid link.
            throw invalidLink();
        }
        tenancy.addMember(userId, invite.getRole(), now);
        invite.accept(userId, now);
        audit.record(tenancy.getId(), userId, "MEMBER_JOINED", "%s joined as %s".formatted(
                TenancyMapper.displayName(user), invite.getRole().label()));
        return new AcceptedInvite(tenancy.getId());
    }

    private String link(String token) {
        String base = properties.webUrl().endsWith("/")
                ? properties.webUrl().substring(0, properties.webUrl().length() - 1)
                : properties.webUrl();
        return base + "/invite/" + token;
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** "asha.rao@gmail.com" → "as•••••@gmail.com": enough to recognise, not enough to harvest. */
    static String mask(String email) {
        int at = email.indexOf('@');
        if (at <= 0) {
            return "another address";
        }
        String local = email.substring(0, at);
        String visible = local.substring(0, Math.min(2, local.length()));
        return visible + "•".repeat(Math.max(3, local.length() - visible.length())) + email.substring(at);
    }

    private static ApiException invalidLink() {
        return new ApiException(HttpStatus.NOT_FOUND, "Invite not valid",
                "This invite link is invalid, has already been used, or has expired. Ask for a new one.");
    }
}
