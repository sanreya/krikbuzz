package com.AccioJob.krikBuzz.prediction;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Reconcile the original cricket-table columns with prediction windows. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class PredictionSchemaMigration implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    public PredictionSchemaMigration(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        boolean postgres = Boolean.TRUE.equals(jdbc.execute((ConnectionCallback<Boolean>)
                c -> "PostgreSQL".equals(c.getMetaData().getDatabaseProductName())));
        if (postgres) {
            // Older Hibernate schemas constrained bucket to enum names.
            var checks = jdbc.queryForList("""
                SELECT conname FROM pg_constraint
                WHERE conrelid=to_regclass('predictions') AND contype='c'
                  AND pg_get_constraintdef(oid) LIKE '%bucket%'
                  AND pg_get_constraintdef(oid) LIKE '%''LOW''%'
                """, String.class);
            for (String check : checks)
                jdbc.execute("ALTER TABLE predictions DROP CONSTRAINT \"" + check.replace("\"", "\"\"") + "\"");
        }
        jdbc.update("""
            UPDATE predictions SET bucket=CASE bucket
              WHEN 'LOW' THEN '0-5' WHEN 'MEDIUM' THEN '6-10' WHEN 'HIGH' THEN '11+' ELSE bucket END
            WHERE bucket IN ('LOW','MEDIUM','HIGH')
            """);
        // The next over has no innings/over row to reference until play begins.
        for (String column : new String[]{"innings_id", "over_id"}) {
            Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema=current_schema() AND lower(table_name)='predictions'
                  AND lower(column_name)=? AND is_nullable='NO'
                """, Integer.class, column);
            if (count != null && count > 0)
                jdbc.execute("ALTER TABLE predictions ALTER COLUMN " + column + " DROP NOT NULL");
        }
        // Preserve previously scored records and populate the new mirrored fields.
        jdbc.update("UPDATE predictions SET points=points_awarded WHERE status='SCORED' AND points IS NULL");
        jdbc.update("""
            UPDATE predictions SET
              match_id=(SELECT w.match_id FROM prediction_windows w WHERE w.id=predictions.window_id),
              created_at=COALESCE(created_at, submitted_at),
              points_awarded=COALESCE(points, points_awarded, 0),
              status=CASE WHEN points IS NULL THEN 'PENDING' ELSE 'SCORED' END
            WHERE match_id IS NULL OR created_at IS NULL OR points_awarded IS NULL OR status IS NULL
            """);
    }
}
