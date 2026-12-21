package com.learning.carelink.account.application;

import com.learning.carelink.account.domain.*;
import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.common.error.ResourceNotFoundException;
import com.learning.carelink.common.security.ClinicalScope;
import com.learning.carelink.notification.application.EmailNotifications;
import com.learning.carelink.notification.domain.NotificationTemplate;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class StaffService {
    private final AccountRepository accounts;
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwords;
    private final EmailNotifications notifications;
    public record Staff(UUID id,String name,String email,String phone,boolean active) {}

    public PageResponse<Staff> staff(Account reviewer,int page,int size) {
        String hospital=hospital(reviewer);
        var request=PageResponse.request(page,size,Sort.unsorted());
        long total=jdbc.queryForObject("SELECT count(*) FROM accounts WHERE role='STAFF' AND hospital_id=?",Long.class,hospital);
        var items=jdbc.query("""
            SELECT a.public_id,s.full_name,a.email,s.phone,a.active FROM accounts a JOIN staff_profiles s ON s.account_id=a.id
            WHERE a.role='STAFF' AND a.hospital_id=? ORDER BY s.full_name,a.id LIMIT ? OFFSET ?
            """,(rs,i)->new Staff(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),rs.getString(4),rs.getBoolean(5)),
                hospital,size,request.getOffset());
        return new PageResponse<>(items,page,size,total,(int)Math.ceil((double)total/size));
    }

    @Transactional
    public Staff create(Account reviewer,String email,String password,String name,String phone,String qualification) {
        String hospital=hospital(reviewer);
        String normalized=email.strip().toLowerCase(Locale.ROOT);
        if(password.getBytes(StandardCharsets.UTF_8).length>72) throw new IllegalArgumentException("Password must fit in 72 UTF-8 bytes.");
        if(accounts.existsByEmail(normalized)) throw new IllegalArgumentException("Account already exists.");
        var account=Account.builder().email(normalized).password(passwords.encode(password))
            .role(Role.STAFF).hospitalId(hospital).verified(true).build();
        account.updateProfileInformation(name,phone,qualification);
        account=accounts.save(account);
        jdbc.update("INSERT INTO staff_profiles(account_id,hospital_id,full_name,phone,qualification) VALUES(?,?,?,?,?)",
            account.getId(),hospital,name.strip(),phone,qualification);
        notifications.enqueue(account,NotificationTemplate.ACCOUNT_CREATED);
        return byAccount(account.getId());
    }

    @Transactional
    public Staff setActive(Account reviewer,UUID id,boolean active) {
        String hospital=hospital(reviewer);
        long accountId=jdbc.query("SELECT id FROM accounts WHERE public_id=? AND role='STAFF' AND hospital_id=?",
            (rs,i)->rs.getLong(1),id,hospital).stream().findFirst().orElseThrow(()->new ResourceNotFoundException("Staff account not found."));
        Account account=accounts.findByIdForUpdate(accountId).orElseThrow();
        if(account.isActive()!=active) {
            account.setActive(active);
            account.invalidateSessions();
            notifications.enqueue(account,active?NotificationTemplate.ACCOUNT_ENABLED:NotificationTemplate.ACCOUNT_DISABLED);
        }
        Staff staff=byAccount(accountId);
        return new Staff(staff.id(),staff.name(),staff.email(),staff.phone(),active);
    }

    private Staff byAccount(long id) {
        return jdbc.queryForObject("""
            SELECT a.public_id,s.full_name,a.email,s.phone,a.active FROM accounts a
            JOIN staff_profiles s ON s.account_id=a.id WHERE a.id=?
            """,(rs,i)->new Staff(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),rs.getString(4),rs.getBoolean(5)),id);
    }
    private static String hospital(Account reviewer) {
        String hospital=ClinicalScope.hospital(reviewer);
        if(hospital==null) throw new org.springframework.security.access.AccessDeniedException("Staff must belong to a hospital.");
        return hospital;
    }
}
