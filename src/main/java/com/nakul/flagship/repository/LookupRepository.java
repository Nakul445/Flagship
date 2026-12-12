package com.nakul.flagship.repository;

import com.nakul.flagship.domain.Environment;
import com.nakul.flagship.domain.Segment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class LookupRepository {

    private final JdbcTemplate jdbc;

    public LookupRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Environment> findEnvironments() {
        return jdbc.query(
            "SELECT id, key, name FROM environments ORDER BY sort_order",
            (rs, rowNum) -> new Environment(rs.getInt("id"), rs.getString("key"), rs.getString("name"))
        );
    }

    public List<Segment> findSegments() {
        return jdbc.query("""
            SELECT s.id, s.key, s.name, COUNT(m.account_id) AS member_count
            FROM segments s
            LEFT JOIN segment_members m ON m.segment_id = s.id
            GROUP BY s.id, s.key, s.name
            ORDER BY s.name
            """,
            (rs, rowNum) -> new Segment(rs.getInt("id"), rs.getString("key"),
                                        rs.getString("name"), rs.getInt("member_count"))
        );
    }
}
