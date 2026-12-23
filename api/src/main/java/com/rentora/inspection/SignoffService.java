package com.rentora.inspection;

import com.rentora.audit.AuditLog;
import com.rentora.common.web.ApiException;
import com.rentora.common.web.WebLinks;
import com.rentora.inspection.InspectionViews.InspectionDetail;
import com.rentora.inspection.InspectionViews.ReviewRequest;
import com.rentora.inspection.InspectionViews.VerificationView;
import com.rentora.storage.PhotoStorage;
import com.rentora.tenancy.Tenancy;
import com.rentora.tenancy.TenancyAccess;
import com.rentora.tenancy.TenancyMapper;
import com.rentora.tenancy.TenancyMember;
import com.rentora.tenancy.TenancyRole;
import com.rentora.user.UserRepository;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Review, sign-off, lock and amendments for a completed inspection.
 *
 * <p>The member who completed the inspection has signed by completing it. Every other member reviews each
 * item (accept, or dispute with a reason and optional photos) and then signs. The inspection locks itself
 * when everyone on both sides has signed; after the review deadline any member can lock it, and anyone who
 * never signed is recorded as "no response".
 */
@Service
public class SignoffService {

    private final InspectionService inspections;
    private final InspectionMapper mapper;
    private final TenancyAccess access;
    private final AmendmentRepository amendments;
    private final UserRepository users;
    private final PhotoStorage storage;
    private final InspectionMailer mailer;
    private final WebLinks links;
    private final AuditLog audit;
    private final Clock clock;

    public SignoffService(InspectionService inspections, InspectionMapper mapper, TenancyAccess access,
            AmendmentRepository amendments, UserRepository users, PhotoStorage storage, InspectionMailer mailer,
            WebLinks links, AuditLog audit, Clock clock) {
        this.inspections = inspections;
        this.mapper = mapper;
        this.access = access;
        this.amendments = amendments;
        this.users = users;
        this.storage = storage;
        this.mailer = mailer;
        this.links = links;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public InspectionDetail review(UUID tenancyId, UUID inspectionId, UUID itemId, UUID userId, ReviewRequest request) {
        Inspection inspection = inspections.loadForUpdate(tenancyId, inspectionId, userId);
        inspection.requireReviewer(userId);
        String comment = request.comment() == null || request.comment().isBlank() ? null : request.comment().strip();
        if (request.decision() == ReviewDecision.DISPUTED && comment == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Reason needed", "Say what you disagree with, so it can be resolved later.");
        }
        InspectionService.item(inspection, itemId).review(userId, request.decision(), comment, clock.instant());
        return mapper.detail(inspection, userId);
    }

    @Transactional
    public InspectionDetail acceptRemaining(UUID tenancyId, UUID inspectionId, UUID userId) {
        Inspection inspection = inspections.loadForUpdate(tenancyId, inspectionId, userId);
        inspection.requireReviewer(userId);
        Instant now = clock.instant();
        inspection.getItems().stream()
                .filter(i -> i.reviewBy(userId).isEmpty())
                .forEach(i -> i.review(userId, ReviewDecision.ACCEPTED, null, now));
        return mapper.detail(inspection, userId);
    }

    @Transactional
    public InspectionDetail sign(UUID tenancyId, UUID inspectionId, UUID userId) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        Inspection inspection = inspections.loadForUpdate(tenancyId, inspectionId, userId);
        TenancyRole role = tenancy.member(userId).orElseThrow().getRole();
        Instant now = clock.instant();
        inspection.sign(userId, role, now);
        long disputes = inspection.getItems().stream()
                .filter(i -> i.reviewBy(userId).map(r -> r.getDecision() == ReviewDecision.DISPUTED).orElse(false))
                .count();
        audit.record(tenancyId, userId, "INSPECTION_SIGNED", "%s signed the %s inspection%s".formatted(
                inspections.name(userId), InspectionService.label(inspection.getType()), disputes == 0 ? ", accepting every item" : " with " + disputes + " disputed "
                        + (disputes == 1 ? "item" : "items")));
        if (tenancy.hasRole(TenancyRole.LANDLORD) && tenancy.hasRole(TenancyRole.TENANT)
                && inspection.everyoneSigned(memberRoles(tenancy).keySet())) {
            lock(tenancy, inspection, userId, now, "Everyone signed, so the inspection is now locked.");
        }
        return mapper.detail(inspection, userId);
    }

    /** Locks after the deadline (non-signers become "no response"), or early if everyone has already signed. */
    @Transactional
    public InspectionDetail finalizeReview(UUID tenancyId, UUID inspectionId, UUID userId) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        Inspection inspection = inspections.loadForUpdate(tenancyId, inspectionId, userId);
        inspection.requireInReview();
        Instant now = clock.instant();
        boolean everyoneSigned = inspection.everyoneSigned(memberRoles(tenancy).keySet());
        if (!everyoneSigned && !inspection.reviewDeadlinePassed(now)) {
            throw new ApiException(HttpStatus.CONFLICT, "Review still open",
                    "The other side has until the review deadline to respond. You can lock it after that.");
        }
        long missing = memberRoles(tenancy).keySet().stream().filter(id -> !inspection.hasSigned(id)).count();
        lock(tenancy, inspection, userId, now, missing == 0
                ? "%s locked the inspection after everyone signed.".formatted(inspections.name(userId))
                : "%s locked the inspection after the review deadline; %d %s recorded as no response."
                        .formatted(inspections.name(userId), missing, missing == 1 ? "person is" : "people are"));
        return mapper.detail(inspection, userId);
    }

    @Transactional
    public InspectionDetail amend(UUID tenancyId, UUID inspectionId, UUID userId, UUID itemId, String text) {
        Inspection inspection = inspections.loadForUpdate(tenancyId, inspectionId, userId);
        if (inspection.getStatus() != InspectionStatus.LOCKED) {
            throw new ApiException(HttpStatus.CONFLICT, "Not locked",
                    "Amendments are for locked inspections. Before that, change the record itself.");
        }
        if (itemId != null) {
            InspectionService.item(inspection, itemId);
        }
        Amendment amendment = amendments.save(new Amendment(inspection.getId(), itemId, userId, text.strip(), clock.instant()));
        audit.record(tenancyId, userId, "INSPECTION_AMENDED", "%s added an amendment to the locked inspection: “%s”"
                .formatted(inspections.name(userId), abbreviate(amendment.getText(), 120)));
        return mapper.detail(inspection, userId);
    }

    /**
     * Integrity check: recomputes the record fingerprint and re-hashes every stored photo, so anyone in the
     * tenancy can confirm nothing changed since it was locked.
     */
    @Transactional(readOnly = true)
    public VerificationView verify(UUID tenancyId, UUID inspectionId, UUID userId) {
        Inspection inspection = inspections.load(tenancyId, inspectionId, userId);
        if (inspection.getStatus() != InspectionStatus.LOCKED) {
            throw new ApiException(HttpStatus.CONFLICT, "Not locked", "Only a locked inspection has a fingerprint to verify.");
        }
        String recomputed = RecordFingerprint.of(inspection);
        int checked = 0;
        int mismatched = 0;
        for (InspectionItem item : inspection.getItems()) {
            for (InspectionPhoto photo : item.getPhotos()) {
                checked++;
                if (!photo.getSha256().equals(hashStored(photo.getStorageKey()))) {
                    mismatched++;
                }
            }
        }
        boolean recordMatches = recomputed.equals(inspection.getRecordHash());
        return new VerificationView(inspection.getRecordHash(), recomputed, recordMatches, checked, mismatched,
                recordMatches && mismatched == 0, clock.instant());
    }

    private void lock(Tenancy tenancy, Inspection inspection, UUID actorId, Instant now, String summary) {
        String fingerprint = RecordFingerprint.of(inspection);
        inspection.lock(memberRoles(tenancy), fingerprint, now);
        audit.record(tenancy.getId(), actorId, "INSPECTION_LOCKED", summary + " Record fingerprint " + fingerprint.substring(0, 16) + "…");
        String link = inspection.getType() == InspectionType.MOVE_IN
                ? links.moveInUrl(tenancy.getId()) : links.moveOutUrl(tenancy.getId());
        tenancy.getMembers().forEach(m -> users.findById(m.getUserId()).ifPresent(u ->
                mailer.locked(u.getEmail(), TenancyMapper.displayName(u), tenancy.getProperty().getNickname(), link,
                        inspection.getType())));
    }

    private static Map<UUID, TenancyRole> memberRoles(Tenancy tenancy) {
        Map<UUID, TenancyRole> roles = new LinkedHashMap<>();
        for (TenancyMember m : tenancy.getMembers()) {
            roles.put(m.getUserId(), m.getRole());
        }
        return roles;
    }

    private String hashStored(String key) {
        try (InputStream in = storage.open(key);
                DigestInputStream digest = new DigestInputStream(in, MessageDigest.getInstance("SHA-256"))) {
            digest.transferTo(OutputStream.nullOutputStream());
            return HexFormat.of().formatHex(digest.getMessageDigest().digest());
        } catch (PhotoStorage.StoredObjectNotFoundException e) {
            return "missing";
        } catch (IOException | NoSuchAlgorithmException e) {
            return "unreadable";
        }
    }

    private static String abbreviate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }
}
