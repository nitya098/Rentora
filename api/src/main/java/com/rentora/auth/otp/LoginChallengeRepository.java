package com.rentora.auth.otp;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LoginChallengeRepository extends JpaRepository<LoginChallenge, UUID> {

    /**
     * The newest open challenge for an email, locked ({@code SELECT ... FOR UPDATE}) until the transaction
     * ends. Two parallel guesses therefore run one after the other, and both are counted.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<LoginChallenge> findFirstByEmailAndConsumedAtIsNullAndInvalidatedAtIsNullOrderByCreatedAtDesc(
            String email);

    /** Cancels any open codes for this email, so only the most recently sent code works. */
    @Modifying
    @Query("""
            update LoginChallenge c set c.invalidatedAt = :now
            where c.email = :email and c.consumedAt is null and c.invalidatedAt is null
            """)
    int invalidateOpenChallenges(@Param("email") String email, @Param("now") Instant now);
}
