package com.tripshield.backend.integration;

import db.migration.V4__flight_amount_decimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import org.flywaydb.core.api.migration.Context;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FlightAmountMigrationTest {
    @Test
    void convertsOnlyAfterEveryExistingAmountIsSafe() throws Exception {
        Context context = mock(Context.class);
        Connection connection = mock(Connection.class);
        Statement query = mock(Statement.class);
        Statement alter = mock(Statement.class);
        ResultSet rows = mock(ResultSet.class);
        when(context.getConnection()).thenReturn(connection);
        when(connection.createStatement()).thenReturn(query, alter);
        when(query.executeQuery(anyString())).thenReturn(rows);
        when(rows.next()).thenReturn(true, true, false);
        when(rows.getString(2)).thenReturn("123.4500", "0.0000000001");
        new V4__flight_amount_decimal().migrate(context);
        verify(alter).execute("ALTER TABLE trip_item MODIFY COLUMN flight_amount DECIMAL(38,10) NULL");
    }

    @Test
    void rejectsInvalidOrLossyValuesBeforeChangingSchema() throws Exception {
        for (String value : new String[] { "not-a-price", "0.00000000001", "1e3", "12345678901234567890123456789" }) {
            Context context = mock(Context.class);
            Connection connection = mock(Connection.class);
            Statement query = mock(Statement.class);
            ResultSet rows = mock(ResultSet.class);
            when(context.getConnection()).thenReturn(connection);
            when(connection.createStatement()).thenReturn(query);
            when(query.executeQuery(anyString())).thenReturn(rows);
            when(rows.next()).thenReturn(true);
            when(rows.getString(2)).thenReturn(value);
            when(rows.getLong(1)).thenReturn(42L);
            IllegalStateException error = assertThrows(IllegalStateException.class, () -> new V4__flight_amount_decimal().migrate(context));
            assertTrue(error.getMessage().contains("id 42"));
            verify(connection, times(1)).createStatement();
            verify(query, never()).execute(anyString());
        }
    }
}
