package com.nakul.flagship.repository;

import com.nakul.flagship.domain.ReasonCount;
import com.nakul.flagship.domain.ReportFilter;
import com.nakul.flagship.domain.ReportRow;
import com.nakul.flagship.domain.ReportSummary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
@Repository
public class ReportRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public ReportRepository(JdbcTemplate jdbcTemplate) {
        this.jdbc = new NamedParameterJdbcTemplate(jdbcTemplate);
    }

    private String evaluationConditions(ReportFilter filter, MapSqlParameterSource params) {
        ZoneId zone = ZoneId.systemDefault();
        params.addValue("environmentId", filter.environmentId());
        params.addValue("fromTs", filter.from().atStartOfDay(zone).toOffsetDateTime());
        // "to" is inclusive in the UI, so compare against midnight of the following day.
        params.addValue("toTs", filter.to().plusDays(1).atStartOfDay(zone).toOffsetDateTime());

        StringBuilder sql = new StringBuilder("""
             AND e.environment_id = :environmentId
             AND e.evaluated_at >= :fromTs
             AND e.evaluated_at <  :toTs
            """);

        if (filter.flagId() != null) {
            sql.append(" AND e.flag_id = :flagId\n");
            params.addValue("flagId", filter.flagId());
        }
        if (filter.segmentId() != null) {
            sql.append(" AND e.account_id IN (SELECT m.account_id FROM segment_members m"
                     + " WHERE m.segment_id = :segmentId)\n");
            params.addValue("segmentId", filter.segmentId());
        }
        return sql.toString();
    }

    public List<ReportRow> findRows(ReportFilter filter) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String conditions = evaluationConditions(filter, params);
        String flagWhere = filter.flagId() != null ? "WHERE f.id = :flagId" : "";

        // %s placeholders are filled only with the fixed fragments built above,
        // never with user input.
        String sql = """
            SELECT f.id, f.key, f.name,
                   fs.enabled, fs.rollout_pct,
                   COUNT(e.id)                            AS total,
                   COUNT(e.id) FILTER (WHERE e.result)    AS enabled_count,
                   COUNT(DISTINCT e.account_id)           AS distinct_accounts,
                   MAX(e.evaluated_at)                    AS last_evaluated
            FROM flags f
            JOIN flag_states fs
                   ON fs.flag_id = f.id
                  AND fs.environment_id = :environmentId
            LEFT JOIN evaluations e
                   ON e.flag_id = f.id
            %s
            %s
            GROUP BY f.id, f.key, f.name, fs.enabled, fs.rollout_pct
            ORDER BY total DESC, f.key
            """.formatted(conditions, flagWhere);

        return jdbc.query(sql, params, (rs, rowNum) -> new ReportRow(
            rs.getInt("id"),
            rs.getString("key"),
            rs.getString("name"),
            rs.getBoolean("enabled"),
            rs.getInt("rollout_pct"),
            rs.getLong("total"),
            rs.getLong("enabled_count"),
            rs.getLong("distinct_accounts"),
            rs.getObject("last_evaluated", OffsetDateTime.class)
        ));
    }

    /** Totals across all matching flags. */
    public ReportSummary findSummary(ReportFilter filter) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String sql = """
            SELECT COUNT(*)                          AS total,
                   COUNT(*) FILTER (WHERE e.result)  AS enabled_count,
                   COUNT(DISTINCT e.account_id)      AS distinct_accounts
            FROM evaluations e
            WHERE TRUE
            %s
            """.formatted(evaluationConditions(filter, params));

        return jdbc.queryForObject(sql, params, (rs, rowNum) -> new ReportSummary(
            rs.getLong("total"), rs.getLong("enabled_count"), rs.getLong("distinct_accounts")));
    }

    public List<ReasonCount> findReasonBreakdown(ReportFilter filter) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String sql = """
            SELECT e.reason, COUNT(*) AS n
            FROM evaluations e
            WHERE TRUE
            %s
            GROUP BY e.reason
            ORDER BY n DESC
            """.formatted(evaluationConditions(filter, params));

        return jdbc.query(sql, params,
            (rs, rowNum) -> new ReasonCount(rs.getString("reason"), rs.getLong("n")));
    }
}
