package com.learning.carelink.notification.application;

import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.common.error.ResourceNotFoundException;
import com.learning.carelink.notification.domain.NotificationTemplate;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationCenter {
    private final JdbcTemplate jdbc;
    private final RealtimeEvents events;
    public record Item(UUID id,String subject,String message,boolean read,Instant createdAt) {}
    public PageResponse<Item> list(long account,boolean unread,int page,int size) {
        var request=PageResponse.request(page,size,Sort.unsorted());
        String filter=" WHERE recipient_id=? AND channel='IN_APP' AND (NOT ? OR read_at IS NULL)";
        long total=jdbc.queryForObject("SELECT count(*) FROM notifications"+filter,Long.class,account,unread);
        var content=jdbc.query("SELECT public_id,template,read_at,created_at FROM notifications"+filter+" ORDER BY id DESC LIMIT ? OFFSET ?",
            (rs,n)->{var template=NotificationTemplate.valueOf(rs.getString(2));return new Item(rs.getObject(1,UUID.class),template.subject(),template.message(),rs.getTimestamp(3)!=null,rs.getTimestamp(4).toInstant());},account,unread,size,request.getOffset());
        return new PageResponse<>(content,page,size,total,(int)Math.ceil((double)total/size));
    }
    public long unread(long account) {
        return jdbc.queryForObject("SELECT count(*) FROM notifications WHERE recipient_id=? AND channel='IN_APP' AND read_at IS NULL",Long.class,account);
    }
    @Transactional
    public void read(long account,UUID id) {
        if(jdbc.update("UPDATE notifications SET read_at=coalesce(read_at,now()) WHERE recipient_id=? AND public_id=? AND channel='IN_APP'",account,id)==0)
            throw new ResourceNotFoundException("Notification not found.");
        events.user(account,"notification.updated");
    }
    @Transactional
    public void readAll(long account) {
        jdbc.update("UPDATE notifications SET read_at=now() WHERE recipient_id=? AND channel='IN_APP' AND read_at IS NULL",account);
        events.user(account,"notification.updated");
    }
}
