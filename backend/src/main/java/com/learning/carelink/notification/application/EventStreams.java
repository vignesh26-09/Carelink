package com.learning.carelink.notification.application;

import com.learning.carelink.account.application.AccountAccessService;
import com.learning.carelink.account.domain.Role;
import com.learning.carelink.auth.application.SessionService;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.common.security.JwtService;
import java.io.IOException;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class EventStreams {
    private final JdbcTemplate jdbc;
    private final JwtService jwt;
    private final SessionService sessions;
    private final AccountAccessService accounts;
    private final ConcurrentHashMap<UUID,Connection> connections=new ConcurrentHashMap<>();
    private static final class Connection {
        final long account;
        final String hospital,family;
        final int revision;
        final Instant expiry;
        final SseEmitter emitter;
        long cursor;
        Instant heartbeat=Instant.now();
        Connection(long account,String hospital,String family,int revision,Instant expiry,SseEmitter emitter,long cursor) {
            this.account=account;this.hospital=hospital;this.family=family;this.revision=revision;this.expiry=expiry;this.emitter=emitter;this.cursor=cursor;
        }
    }
    private record Event(long id,String type) {}

    public SseEmitter open(AccountUserDetails user,String bearer,String lastEventId) {
        long account=user.getAccount().getId();
        String family=jwt.extractClaim(bearer,c->c.get("sid",String.class));
        Instant expiry=jwt.extractClaim(bearer,io.jsonwebtoken.Claims::getExpiration).toInstant();
        long lifetime=Math.max(1,expiry.toEpochMilli()-System.currentTimeMillis());
        String hospital=null;
        if(user.getAccount().getRole()==Role.STAFF || (user.getAccount().getRole()==Role.CLINIC_ADMIN && !user.getAccount().isMasterAdmin())) hospital=user.getAccount().getHospitalId();
        long cursor=jdbc.queryForObject("SELECT coalesce(max(id),0) FROM realtime_events",Long.class);
        if(lastEventId!=null && lastEventId.matches("[0-9]{1,18}")) cursor=Math.min(cursor,Long.parseLong(lastEventId));
        UUID id=UUID.randomUUID();
        SseEmitter emitter=new SseEmitter(lifetime);
        Connection connection=new Connection(account,hospital,family,user.getAccount().getPasswordRevision(),expiry,emitter,cursor);
        synchronized(connections) {
            if(connections.size()>=1000 || connections.values().stream().filter(c->c.account==account).count()>=5)
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Too many event connections.");
            connections.put(id,connection);
        }
        emitter.onCompletion(()->connections.remove(id));
        emitter.onTimeout(()->connections.remove(id));
        emitter.onError(ex->connections.remove(id));
        try {emitter.send(SseEmitter.event().name("ready").data("connected"));}
        catch(IOException ex) {connections.remove(id);emitter.complete();}
        return emitter;
    }

    @Scheduled(fixedDelay=2000)
    public void dispatch() {
        connections.forEach((id,c)->{
            try {
                var account=accounts.findById(c.account).orElse(null);
                if(account==null || !account.isActive() || !account.isVerified() || account.getPasswordRevision()!=c.revision
                        || !Instant.now().isBefore(c.expiry) || !sessions.isActive(c.account,c.family)) {close(id,c);return;}
                var values=jdbc.query("""
                    SELECT id,event_type FROM realtime_events WHERE id>? AND (recipient_id=? OR (recipient_id IS NULL AND hospital_id=?))
                    ORDER BY id LIMIT 100
                    """,(rs,n)->new Event(rs.getLong(1),rs.getString(2)),c.cursor,c.account,c.hospital);
                for(Event value:values) {
                    c.emitter.send(SseEmitter.event().id(Long.toString(value.id())).name(value.type()).data("invalidate"));
                    c.cursor=value.id();
                }
                if(Instant.now().isAfter(c.heartbeat.plusSeconds(25))) {
                    c.emitter.send(SseEmitter.event().comment("heartbeat"));c.heartbeat=Instant.now();
                }
            } catch(IOException | IllegalStateException ex) {close(id,c);}
        });
    }
    private void close(UUID id,Connection connection) {connections.remove(id);connection.emitter.complete();}
    @Scheduled(fixedDelay=3600000)
    public void retain() {jdbc.update("DELETE FROM realtime_events WHERE created_at<now()-interval '1 day'");}
}
