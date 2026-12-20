package com.learning.carelink.auth.domain;

import com.learning.carelink.auth.domain.AccountEmailCode;
import com.learning.carelink.auth.domain.AccountEmailCode.Purpose;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountEmailCodeRepository extends JpaRepository<AccountEmailCode, Long> {
    Optional<AccountEmailCode> findByAccountIdAndPurpose(Long accountId, Purpose purpose);
}
