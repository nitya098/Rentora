package com.rentora.rent;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    Optional<Payment> findByGatewayOrderId(String gatewayOrderId);

    @Query("select p from Payment p where p.tenancyId = :tenancyId order by p.createdAt desc")
    List<Payment> findForTenancy(UUID tenancyId);

    /** Row lock, so the checkout callback and a webhook for the same order are handled one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id")
    Optional<Payment> findForUpdate(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.gatewayOrderId = :orderId")
    Optional<Payment> findByOrderForUpdate(String orderId);

    @Query("select p.id from Payment p where p.status = com.rentora.rent.PaymentStatus.CREATED and p.createdAt < :before order by p.createdAt")
    List<UUID> findOpenOrdersCreatedBefore(Instant before);
}
