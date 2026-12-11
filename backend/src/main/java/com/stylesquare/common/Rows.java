package com.stylesquare.common;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class Rows {
    private final JdbcTemplate db;

    public Rows(JdbcTemplate db) {
        this.db = db;
    }

    public JdbcTemplate jdbc() { return db; }

    public Map<String, Object> one(String sql, Object... values) {
        return list(sql, values).stream().findFirst()
            .orElseThrow(() -> ApiErrors.missing("Record not found."));
    }

    public List<Map<String, Object>> list(String sql, Object... values) {
        return db.queryForList(sql, values);
    }

    public int update(String sql, Object... values) {
        return db.update(sql, values);
    }

    public long insert(String sql, Object... values) {
        var key = new GeneratedKeyHolder();
        db.update(connection -> {
            var statement = connection.prepareStatement(sql, java.sql.Statement.RETURN_GENERATED_KEYS);
            for (int index = 0; index < values.length; index++) statement.setObject(index + 1, values[index]);
            return statement;
        }, key);
        return java.util.Objects.requireNonNull(key.getKey()).longValue();
    }

    public void lockUser(long id) {
        one("SELECT id FROM users WHERE id=? FOR UPDATE", id);
    }

    public static long id(Map<String, Object> row, String key) {
        return ((Number) row.get(key)).longValue();
    }

    public static boolean flag(Map<String, Object> row, String key) {
        return row.get(key) instanceof Boolean value ? value : id(row, key) != 0;
    }
}


