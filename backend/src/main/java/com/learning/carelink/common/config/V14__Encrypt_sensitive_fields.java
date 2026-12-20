package com.learning.carelink.common.config;

import com.learning.carelink.common.security.DataCipher;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

public class V14__Encrypt_sensitive_fields extends BaseJavaMigration {
    private final DataCipher cipher;
    public V14__Encrypt_sensitive_fields(DataCipher cipher) { this.cipher=cipher; }

    @Override public void migrate(Context context) throws SQLException {
        encrypt(context.getConnection(),"doctor_profiles","registration_number","doctor-registration");
        encrypt(context.getConnection(),"patient_profiles","allergies","patient-allergies");
        encrypt(context.getConnection(),"patient_profiles","conditions","patient-conditions");
        encrypt(context.getConnection(),"consultations","notes","consultation-notes");
    }

    private void encrypt(Connection connection,String table,String column,String purpose) throws SQLException {
        long cursor=0;
        while (true) {
            var rows=new ArrayList<Row>();
            try(var query=connection.prepareStatement("SELECT id,"+column+" FROM "+table+" WHERE id>? AND "+column+" IS NOT NULL ORDER BY id LIMIT 500")) {
                query.setLong(1,cursor);
                try(var result=query.executeQuery()) {
                    while(result.next()) rows.add(new Row(result.getLong(1),result.getString(2)));
                }
            }
            if(rows.isEmpty()) return;
            try(var update=connection.prepareStatement("UPDATE "+table+" SET "+column+"=? WHERE id=?")) {
                for(var row:rows) {
                    update.setString(1,cipher.encrypt(row.value(),purpose));
                    update.setLong(2,row.id());
                    update.addBatch();
                    cursor=row.id();
                }
                update.executeBatch();
            }
        }
    }
    private record Row(long id,String value) {}
}
