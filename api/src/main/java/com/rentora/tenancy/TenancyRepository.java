package com.rentora.tenancy;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TenancyRepository extends JpaRepository<Tenancy, UUID> {

    /** Every tenancy the user belongs to, newest first. Property is fetched to avoid N+1 queries. */
    @Query("""
            select distinct t from Tenancy t
            join fetch t.property
            join t.members m
            where m.userId = :userId
            order by t.createdAt desc
            """)
    List<Tenancy> findAllForMember(@Param("userId") UUID userId);

    /** IDs of tenancies in a status, for background jobs that then handle each one in its own transaction. */
    @Query("select t.id from Tenancy t where t.status = :status order by t.createdAt")
    List<UUID> findIdsByStatus(@Param("status") TenancyStatus status);
}
