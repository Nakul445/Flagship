package com.nakul.flagship.repository;

import com.nakul.flagship.domain.Flag;
import com.nakul.flagship.domain.FlagForm;
import com.nakul.flagship.domain.FlagState;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * All SQL for Requirement 1: the flags table (main) and its supporting tables
 * flag_states and flag_rules.
 *
 * Every value from the user is passed as a ? parameter, never concatenateFd into
 * the SQL string. The driver sends the SQL and the values separately, so user
 * input can't change the meaning of a query (this is the SQL injection protection).
 */
@Repository
public class FlagRepository {

    private final JdbcTemplate jdbc;

    public FlagRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Converts one row of the flags table into a Flag object. */
    private static final RowMapper<Flag> FLAG_MAPPER = (rs, rowNum) -> new Flag(
        rs.getInt("id"),
        rs.getString("key"),
        rs.getString("name"),
        rs.getString("description"),
        rs.getBoolean("default_value"),
        rs.getObject("updated_at", OffsetDateTime.class)
    );

    // ------------------------------------------------------------------ reads

    public List<Flag> findAll() {
        return jdbc.query(
            "SELECT id, key, name, description, default_value, updated_at FROM flags ORDER BY key",
            FLAG_MAPPER
        );
    }

    public Optional<Flag> findById(int id) {
        try {
            return Optional.ofNullable(jdbc.queryForObject(
                "SELECT id, key, name, description, default_value, updated_at FROM flags WHERE id = ?",
                FLAG_MAPPER, id));
        } catch (EmptyResultDataAccessException e) {
            return Optional.empty();
        }
    }

    /** Every flag's state in every environment: flagId -> (environmentId -> state). */
    public Map<Integer, Map<Integer, FlagState>> findAllStates() {
        Map<Integer, Map<Integer, FlagState>> result = new HashMap<>();
        jdbc.query("SELECT flag_id, environment_id, enabled, rollout_pct FROM flag_states", rs -> {
            result.computeIfAbsent(rs.getInt("flag_id"), k -> new HashMap<>())
                  .put(rs.getInt("environment_id"),
                       new FlagState(rs.getInt("environment_id"), rs.getBoolean("enabled"),
                                     rs.getInt("rollout_pct")));
        });
        return result;
    }

    /** One flag's state per environment: environmentId -> state. */
    public Map<Integer, FlagState> findStates(int flagId) {
        Map<Integer, FlagState> result = new LinkedHashMap<>();
        jdbc.query(
            "SELECT environment_id, enabled, rollout_pct FROM flag_states WHERE flag_id = ?",
            rs -> {
                result.put(rs.getInt("environment_id"),
                           new FlagState(rs.getInt("environment_id"), rs.getBoolean("enabled"),
                                         rs.getInt("rollout_pct")));
            },
            flagId);
        return result;
    }

    /** One flag's segment rules: segmentId -> ALLOW / BLOCK. */
    public Map<Integer, String> findRules(int flagId) {
        Map<Integer, String> result = new LinkedHashMap<>();
        jdbc.query(
            "SELECT segment_id, rule_type FROM flag_rules WHERE flag_id = ?",
            rs -> { result.put(rs.getInt("segment_id"), rs.getString("rule_type")); },
            flagId);
        return result;
    }

    /** Readable rule summaries for the list page: flagId -> ["ALLOW beta-testers", ...]. */
    public Map<Integer, List<String>> findRuleSummaries() {
        Map<Integer, List<String>> result = new HashMap<>();
        jdbc.query("""
            SELECT r.flag_id, r.rule_type, s.key AS segment_key
            FROM flag_rules r
            JOIN segments s ON s.id = r.segment_id
            ORDER BY r.rule_type DESC, s.key
            """,
            rs -> {
                result.computeIfAbsent(rs.getInt("flag_id"), k -> new ArrayList<>())
                      .add(rs.getString("rule_type") + " " + rs.getString("segment_key"));
            });
        return result;
    }

    // ----------------------------------------------------------------- writes

    /** Inserts into flags and returns the generated id. */
    public int insert(FlagForm form) {
        Integer id = jdbc.queryForObject("""
            INSERT INTO flags (key, name, description, default_value)
            VALUES (?, ?, ?, ?)
            RETURNING id
            """,
            Integer.class,
            form.getKey(), form.getName(), form.getDescription(), form.isDefaultValue());
        return id;
    }

    /** Updates a flag. The key is deliberately not editable once created. Returns rows affected. */
    public int update(int id, FlagForm form) {
        return jdbc.update("""
            UPDATE flags
            SET name = ?, description = ?, default_value = ?, updated_at = now()
            WHERE id = ?
            """,
            form.getName(), form.getDescription(), form.isDefaultValue(), id);
    }

    /** Inserts the flag's state in one environment, or updates it if the row already exists. */
    public void upsertState(int flagId, FlagState state) {
        jdbc.update("""
            INSERT INTO flag_states (flag_id, environment_id, enabled, rollout_pct)
            VALUES (?, ?, ?, ?)
            ON CONFLICT (flag_id, environment_id)
            DO UPDATE SET enabled = EXCLUDED.enabled, rollout_pct = EXCLUDED.rollout_pct
            """,
            flagId, state.environmentId(), state.enabled(), state.rolloutPct());
    }

    public void deleteRules(int flagId) {
        jdbc.update("DELETE FROM flag_rules WHERE flag_id = ?", flagId);
    }

    public void insertRule(int flagId, int segmentId, String ruleType) {
        jdbc.update(
            "INSERT INTO flag_rules (flag_id, segment_id, rule_type) VALUES (?, ?, ?)",
            flagId, segmentId, ruleType);
    }

    /**
     * Deletes a flag. ON DELETE CASCADE in the schema also removes its flag_states,
     * flag_rules and evaluations rows. Returns rows affected (0 if it didn't exist).
     */
    public int delete(int id) {
        return jdbc.update("DELETE FROM flags WHERE id = ?", id);
    }
}
