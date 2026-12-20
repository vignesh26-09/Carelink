package com.learning.carelink.account.application;

import com.learning.carelink.account.domain.Account;
import com.learning.carelink.account.domain.AccountRepository;
import com.learning.carelink.account.domain.Role;
import java.util.*;
import org.springframework.data.domain.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AccountAccessService {
    private final AccountRepository repository;

    public Optional<Account> findById(Long id) { return repository.findById(id); }
    public Optional<Account> findByEmail(String email) { return repository.findByEmail(email); }
    public Optional<Account> findByEmailForUpdate(String email) { return repository.findByEmailForUpdate(email); }
    public Optional<Account> findByIdForUpdate(Long id) { return repository.findByIdForUpdate(id); }
    public boolean existsByEmail(String email) { return repository.existsByEmail(email); }
    public boolean existsByGoogleSubject(String subject) { return repository.existsByGoogleSubject(subject); }
    public List<Account> findByRoleAndActiveTrue(Role role) { return repository.findByRoleAndActiveTrue(role); }
    public Account save(Account account) { return repository.save(account); }
}
