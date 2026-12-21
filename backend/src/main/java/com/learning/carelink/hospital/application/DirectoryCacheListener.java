package com.learning.carelink.hospital.application;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import lombok.RequiredArgsConstructor;
import org.postgresql.PGConnection;
import org.springframework.cache.CacheManager;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

/** PostgreSQL notifications are delivered after commit and shared by every app instance. */
@Component @RequiredArgsConstructor
public class DirectoryCacheListener implements SmartLifecycle {
    private final DataSource dataSource;
    private final CacheManager caches;
    private volatile boolean running;
    private Thread worker;
    @Override public synchronized void start() {
        if(running) return;running=true;
        worker=Thread.ofPlatform().daemon(true).name("directory-cache-listener").start(this::listen);
    }
    private void listen() {
        while(running) {
            try(Connection connection=dataSource.getConnection();var statement=connection.createStatement()) {
                connection.setAutoCommit(true);
                statement.execute("LISTEN carelink_directory_changed");
                invalidate(); // Reconnect may have missed updates.
                PGConnection postgres=connection.unwrap(PGConnection.class);
                while(running) {
                    var notices=postgres.getNotifications(1000);
                    if(notices!=null && notices.length>0) invalidate();
                }
                statement.execute("UNLISTEN carelink_directory_changed");
            } catch(SQLException ex) {
                invalidate();
                if(!running) return;
                try{Thread.sleep(2000);}catch(InterruptedException ignored){if(!running)return;}
            }
        }
    }
    private void invalidate() {for(String name:caches.getCacheNames()){var cache=caches.getCache(name);if(cache!=null)cache.invalidate();}}
    @Override public synchronized void stop() {
        running=false;
        if(worker!=null){worker.interrupt();try{worker.join(3500);}catch(InterruptedException ex){Thread.currentThread().interrupt();}}
    }
    @Override public boolean isRunning(){return running;}
}
