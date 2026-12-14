package com.rasio.shared.config;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.ResultSetMetaData;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class StringQuery {
    private final JdbcTemplate jdbc;

    public StringQuery(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // Preserve the legacy OTC DTO contract: SQL values are strings, including exact decimals.
    public List<Map<String, String>> query(String sql, Object... args) {
        return jdbc.query(sql, (row, index) -> {
            ResultSetMetaData meta = row.getMetaData();
            Map<String, String> values = new LinkedHashMap<>();
            for (int i = 1; i <= meta.getColumnCount(); i++) {
                values.put(meta.getColumnLabel(i), row.getString(i));
            }
            return values;
        }, args);
    }
}
