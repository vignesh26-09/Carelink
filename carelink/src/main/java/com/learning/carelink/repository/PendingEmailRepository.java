package com.learning.carelink.repository;

import com.learning.carelink.entity.PendingEmail;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface PendingEmailRepository extends JpaRepository<PendingEmail, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PendingEmail> findFirstBySendAfterLessThanEqualOrderBySendAfterAscIdAsc(Instant now);
}
