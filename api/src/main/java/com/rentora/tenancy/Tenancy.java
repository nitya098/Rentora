package com.rentora.tenancy;

import com.rentora.common.web.ApiException;
import com.rentora.property.Property;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;

/**
 * A rental agreement between one landlord and one or more tenants for a property.
 *
 * <p>Two-party confirmation: the property details and {@link TenancyTerms} carry a version number. Any
 * change bumps the version and clears everyone else's confirmation, so a tenancy only becomes ACTIVE when
 * every member has confirmed exactly the same details. After that the details are locked.
 */
@Entity
@Table(name = "tenancies")
public class Tenancy {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "property_id", nullable = false)
    private Property property;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TenancyStatus status;

    @Column(name = "monthly_rent_paise", nullable = false)
    private long monthlyRentPaise;

    @Column(name = "security_deposit_paise", nullable = false)
    private long securityDepositPaise;

    @Column(name = "rent_due_day", nullable = false)
    private int rentDueDay;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "notice_period_days", nullable = false)
    private int noticePeriodDays;

    @Column(name = "terms_version", nullable = false)
    private int termsVersion;

    @Column(name = "activated_at")
    private Instant activatedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "lock_version", nullable = false)
    private long lockVersion;

    @OneToMany(mappedBy = "tenancy", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("joinedAt ASC")
    private List<TenancyMember> members = new ArrayList<>();

    protected Tenancy() {
        // for JPA
    }

    public Tenancy(Property property, TenancyTerms terms, UUID creatorId, TenancyRole creatorRole, Instant now) {
        this.property = property;
        applyTerms(terms);
        this.termsVersion = 1;
        this.status = TenancyStatus.DRAFT;
        this.createdBy = creatorId;
        this.createdAt = now;
        this.updatedAt = now;
        TenancyMember creator = new TenancyMember(this, creatorId, creatorRole, now);
        creator.confirm(termsVersion, now); // the creator entered these details, so they agree to them
        members.add(creator);
    }

    // ---- terms and confirmation ----

    public TenancyTerms terms() {
        return new TenancyTerms(
                monthlyRentPaise, securityDepositPaise, rentDueDay, startDate, endDate, noticePeriodDays);
    }

    /** Returns true if the terms changed (and therefore everyone else must confirm again). */
    public boolean updateTerms(TenancyTerms terms, UUID actorId, Instant now) {
        requireEditable();
        if (terms.equals(terms())) {
            return false;
        }
        applyTerms(terms);
        detailsChanged(actorId, now);
        return true;
    }

    /**
     * Something both sides agreed on changed (terms or property details): start a new version that only
     * the person who made the change has confirmed.
     */
    public void detailsChanged(UUID actorId, Instant now) {
        requireEditable();
        termsVersion++;
        members.forEach(TenancyMember::clearConfirmation);
        member(actorId).ifPresent(m -> m.confirm(termsVersion, now));
        updatedAt = now;
        refreshStatus(now);
    }

    /**
     * Records that a member agrees to {@code version}. Fails with 409 if the details changed since they
     * looked, so nobody can confirm something they haven't seen.
     */
    public void confirm(UUID userId, int version, Instant now) {
        requireEditable();
        if (version != termsVersion) {
            throw new ApiException(HttpStatus.CONFLICT, "Details changed",
                    "The details were changed since you opened them. Review the latest version and confirm again.");
        }
        TenancyMember member = member(userId).orElseThrow();
        member.confirm(termsVersion, now);
        updatedAt = now;
        refreshStatus(now);
    }

    // ---- membership ----

    public TenancyMember addMember(UUID userId, TenancyRole role, Instant now) {
        if (status == TenancyStatus.CANCELLED) {
            throw new ApiException(HttpStatus.CONFLICT, "Tenancy cancelled", "This tenancy has been cancelled.");
        }
        if (member(userId).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "Already a member", "You are already part of this tenancy.");
        }
        if (role == TenancyRole.LANDLORD && hasRole(TenancyRole.LANDLORD)) {
            throw new ApiException(HttpStatus.CONFLICT, "Landlord already set", "This tenancy already has a landlord.");
        }
        if (status == TenancyStatus.ACTIVE) {
            // Joining an active tenancy (e.g. a new flatmate) would need everyone to re-confirm: not supported yet.
            throw new ApiException(HttpStatus.CONFLICT, "Tenancy already active",
                    "This tenancy is already active and can't take new members.");
        }
        TenancyMember member = new TenancyMember(this, userId, role, now);
        members.add(member);
        updatedAt = now;
        refreshStatus(now);
        return member;
    }

    public Optional<TenancyMember> member(UUID userId) {
        return members.stream().filter(m -> m.getUserId().equals(userId)).findFirst();
    }

    public boolean hasRole(TenancyRole role) {
        return members.stream().anyMatch(m -> m.getRole() == role);
    }

    public void cancel(Instant now) {
        requireEditable();
        status = TenancyStatus.CANCELLED;
        cancelledAt = now;
        updatedAt = now;
    }

    private void refreshStatus(Instant now) {
        if (!status.isEditable()) {
            return;
        }
        boolean bothSides = hasRole(TenancyRole.LANDLORD) && hasRole(TenancyRole.TENANT);
        boolean allConfirmed = members.stream().allMatch(m -> m.hasConfirmed(termsVersion));
        if (bothSides && allConfirmed) {
            status = TenancyStatus.ACTIVE;
            activatedAt = now;
        } else {
            status = bothSides ? TenancyStatus.PENDING_CONFIRMATION : TenancyStatus.DRAFT;
        }
    }

    public void requireEditable() {
        if (!status.isEditable()) {
            throw new ApiException(HttpStatus.CONFLICT, "Details locked",
                    status == TenancyStatus.ACTIVE
                            ? "Both sides have confirmed this tenancy, so its details are locked."
                            : "This tenancy has been cancelled.");
        }
    }

    private void applyTerms(TenancyTerms t) {
        this.monthlyRentPaise = t.monthlyRentPaise();
        this.securityDepositPaise = t.securityDepositPaise();
        this.rentDueDay = t.rentDueDay();
        this.startDate = t.startDate();
        this.endDate = t.endDate();
        this.noticePeriodDays = t.noticePeriodDays();
    }

    // ---- getters ----

    /** The deposit is settled: the tenancy is over. */
    public void end(Instant now) {
        if (status != TenancyStatus.ACTIVE) {
            throw new IllegalStateException("Only an active tenancy can end");
        }
        status = TenancyStatus.ENDED;
        updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public Property getProperty() {
        return property;
    }

    public TenancyStatus getStatus() {
        return status;
    }

    public int getTermsVersion() {
        return termsVersion;
    }

    public Instant getActivatedAt() {
        return activatedAt;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public List<TenancyMember> getMembers() {
        return members;
    }
}
