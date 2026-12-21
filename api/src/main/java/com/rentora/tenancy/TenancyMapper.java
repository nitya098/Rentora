package com.rentora.tenancy;

import com.rentora.property.Property;
import com.rentora.property.PropertyDetails;
import com.rentora.property.Room;
import com.rentora.tenancy.TenancyViews.InviteView;
import com.rentora.tenancy.TenancyViews.ItemView;
import com.rentora.tenancy.TenancyViews.MemberView;
import com.rentora.tenancy.TenancyViews.PropertyView;
import com.rentora.tenancy.TenancyViews.RoomView;
import com.rentora.tenancy.TenancyViews.TenancyDetail;
import com.rentora.tenancy.TenancyViews.TenancySummary;
import com.rentora.tenancy.TenancyViews.TermsView;
import com.rentora.tenancy.invite.TenancyInvite;
import com.rentora.user.User;
import com.rentora.user.UserRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Builds response views. Must run inside a transaction because it walks lazy associations. */
@Component
public class TenancyMapper {

    private final UserRepository users;

    public TenancyMapper(UserRepository users) {
        this.users = users;
    }

    public TenancyDetail detail(Tenancy tenancy, UUID viewerId, List<TenancyInvite> pendingInvites) {
        Map<UUID, User> people = usersById(tenancy.getMembers().stream().map(TenancyMember::getUserId).toList());
        TenancyMember me = tenancy.member(viewerId).orElseThrow();
        return new TenancyDetail(
                tenancy.getId(),
                tenancy.getStatus(),
                me.getRole(),
                tenancy.getTermsVersion(),
                me.hasConfirmed(tenancy.getTermsVersion()),
                tenancy.getStatus().isEditable(),
                property(tenancy.getProperty()),
                terms(tenancy.terms()),
                tenancy.getMembers().stream()
                        .map(m -> member(m, people.get(m.getUserId()), tenancy.getTermsVersion(), viewerId))
                        .toList(),
                pendingInvites.stream()
                        .map(i -> new InviteView(i.getId(), i.getRole(), i.getEmail(), i.getCreatedAt(), i.getExpiresAt()))
                        .toList(),
                tenancy.getProperty().getRooms().stream().map(TenancyMapper::room).toList(),
                tenancy.getCreatedAt(),
                tenancy.getActivatedAt());
    }

    public List<TenancySummary> summaries(List<Tenancy> tenancies, UUID viewerId) {
        Map<UUID, User> people = usersById(tenancies.stream()
                .flatMap(t -> t.getMembers().stream())
                .map(TenancyMember::getUserId)
                .distinct()
                .toList());
        return tenancies.stream().map(t -> {
            TenancyMember me = t.member(viewerId).orElseThrow();
            List<String> others = t.getMembers().stream()
                    .filter(m -> !m.getUserId().equals(viewerId))
                    .map(m -> displayName(people.get(m.getUserId())))
                    .toList();
            return new TenancySummary(
                    t.getId(),
                    t.getStatus(),
                    me.getRole(),
                    t.getProperty().getNickname(),
                    t.getProperty().getCity(),
                    t.terms().monthlyRentPaise(),
                    t.terms().startDate(),
                    others,
                    t.getStatus().isEditable() && !me.hasConfirmed(t.getTermsVersion()));
        }).toList();
    }

    public static RoomView room(Room room) {
        return new RoomView(
                room.getId(),
                room.getName(),
                room.getRoomType(),
                room.getItems().stream()
                        .map(i -> new ItemView(i.getId(), i.getName(), i.getCategory(), i.getQuantity()))
                        .toList());
    }

    public static String displayName(User user) {
        if (user == null) {
            return "Unknown";
        }
        return user.getDisplayName() != null ? user.getDisplayName() : user.getEmail();
    }

    private Map<UUID, User> usersById(Collection<UUID> ids) {
        return users.findAllById(ids).stream().collect(Collectors.toMap(User::getId, Function.identity()));
    }

    private static MemberView member(TenancyMember m, User user, int version, UUID viewerId) {
        return new MemberView(
                m.getUserId(),
                displayName(user),
                user != null ? user.getEmail() : null,
                m.getRole(),
                m.hasConfirmed(version),
                m.hasConfirmed(version) ? m.getConfirmedAt() : null,
                m.getUserId().equals(viewerId));
    }

    private static PropertyView property(Property p) {
        PropertyDetails d = p.details();
        return new PropertyView(p.getId(), d.nickname(), d.addressLine1(), d.addressLine2(), d.locality(), d.city(),
                d.state(), d.pincode(), d.propertyType());
    }

    private static TermsView terms(TenancyTerms t) {
        return new TermsView(t.monthlyRentPaise(), t.securityDepositPaise(), t.rentDueDay(), t.startDate(),
                t.endDate(), t.noticePeriodDays());
    }
}
