package db.migration;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/** Refuses conversion before any DDL if a stored price cannot be represented exactly. */
public class V4__flight_amount_decimal extends BaseJavaMigration {
    @Override
    public void migrate(Context context) throws Exception {
        var connection = context.getConnection();
        try (var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT id, flight_amount FROM trip_item WHERE flight_amount IS NOT NULL")) {
            while (rows.next()) {
                String value = rows.getString(2);
                try {
                    if (!value.trim().matches("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)"))
                        throw new NumberFormatException("not a plain decimal");
                    BigDecimal decimal = new BigDecimal(value.trim()).setScale(10, RoundingMode.UNNECESSARY);
                    if (decimal.precision() > 38) throw new ArithmeticException("out of range");
                } catch (NumberFormatException | ArithmeticException ex) {
                    throw new IllegalStateException("Cannot migrate flight_amount for trip_item id " + rows.getLong(1)
                            + "; the stored value is not exactly representable as DECIMAL(38,10). Correct it after reviewing a backup.", ex);
                }
            }
        }
        try (var statement = connection.createStatement()) {
            statement.execute("ALTER TABLE trip_item MODIFY COLUMN flight_amount DECIMAL(38,10) NULL");
        }
    }
}
