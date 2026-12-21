package com.rentora.user;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, UUID> {

    /** Expects an already normalised email; see {@link User#normalizeEmail(String)}. */
    Optional<User> findByEmail(String email);
}
