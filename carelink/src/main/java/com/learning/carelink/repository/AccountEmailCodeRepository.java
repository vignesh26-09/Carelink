package com.learning.carelink.repository;

import com.learning.carelink.entity.AccountEmailCode;
import com.learning.carelink.entity.AccountEmailCode.Purpose;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountEmailCodeRepository extends JpaRepository<AccountEmailCode, Long> {
    Optional<AccountEmailCode> findByAccountIdAndPurpose(Long accountId, Purpose purpose);
}
