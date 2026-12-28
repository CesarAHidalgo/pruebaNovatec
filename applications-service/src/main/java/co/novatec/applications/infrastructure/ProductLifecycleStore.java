package co.novatec.applications.infrastructure;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
@Component
public class ProductLifecycleStore {
    private final JdbcTemplate jdbc;
    public ProductLifecycleStore(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    // Must run within the same transaction as creation, approval or event consumption.
    // Serializes local operations per product, without a distributed lock.
    public long lock(String code) {
        jdbc.update("INSERT INTO product_lifecycle(product_code, last_deactivated_version) VALUES (?, -1) ON CONFLICT DO NOTHING", code);
        return jdbc.queryForObject("SELECT last_deactivated_version FROM product_lifecycle WHERE product_code = ? FOR UPDATE", Long.class, code);
    }
    public int deactivate(String code, long version) {
        long effectiveVersion = Math.max(lock(code), version);
        jdbc.update("UPDATE product_lifecycle SET last_deactivated_version = ? WHERE product_code = ?", effectiveVersion, code);
        return jdbc.update("""
            UPDATE applications SET status = 'REJECTED', rejection_reason = 'producto desactivado',
              updated_at = CURRENT_TIMESTAMP, version = version + 1
            WHERE product_code = ? AND status = 'PENDING' AND product_version <= ?
            """, code, effectiveVersion);
    }
}
