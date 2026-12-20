package com.learning.carelink.repository;
import org.springframework.data.jpa.repository.JpaRepository;
import com.learning.carelink.entity.Account;
import com.learning.carelink.enums.Role;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountRepository extends JpaRepository<Account ,Long> {
       Optional <Account>findByEmail(String email);
       boolean existsByEmail(String email);
       boolean existsByGoogleSubject(String subject);
       boolean existsByMasterAdminTrue();
       List<Account> findByRoleAndActiveTrue(Role role);
       List<Account> findByRoleAndMasterAdminFalseOrderByEmailAsc(Role role);

       @Lock(LockModeType.PESSIMISTIC_WRITE)
       @Query("select account from Account account where account.id = :id")
       Optional<Account> findByIdForUpdate(@Param("id") Long id);

       @Lock(LockModeType.PESSIMISTIC_WRITE)
       @Query("select account from Account account where account.email = :email")
       Optional<Account> findByEmailForUpdate(@Param("email") String email);
    
}
