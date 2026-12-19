package com.fertilizer.backend.knowledge;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** FE-08: tri thức kỹ thuật do quản lý nhập; bot chỉ đọc qua công cụ tra_cuu_kien_thuc. */
@Service
public class KnowledgeService {

    public static final int MAX_RESULTS = 3;
    public static final int MAX_BODY_IN_RESULT = 600;

    public record Item(long id, String title, String body, String updatedBy, OffsetDateTime updatedAt) {}

    private final JdbcClient jdbc;

    public KnowledgeService(DataSource dataSource) {
        this.jdbc = JdbcClient.create(dataSource);
    }

    public List<Item> list() {
        return jdbc.sql("SELECT id, title, body, updated_by, updated_at FROM knowledge_item ORDER BY updated_at DESC, id DESC LIMIT 200")
                .query((rs, i) -> new Item(rs.getLong("id"), rs.getString("title"), rs.getString("body"),
                        rs.getString("updated_by"), rs.getObject("updated_at", OffsetDateTime.class)))
                .list();
    }

    public long create(String title, String body, String by) {
        return jdbc.sql("INSERT INTO knowledge_item(title, body, updated_by) VALUES (:t, :b, :u) RETURNING id")
                .param("t", title.trim()).param("b", body.trim()).param("u", by)
                .query(Long.class).single();
    }

    public boolean update(long id, String title, String body, String by) {
        return jdbc.sql("UPDATE knowledge_item SET title = :t, body = :b, updated_by = :u, updated_at = now() WHERE id = :id")
                .param("t", title.trim()).param("b", body.trim()).param("u", by).param("id", id)
                .update() == 1;
    }

    public boolean delete(long id) {
        return jdbc.sql("DELETE FROM knowledge_item WHERE id = :id").param("id", id).update() == 1;
    }

    /**
     * Tìm theo từ khóa trong tiêu đề và nội dung (mục nào khớp nhiều từ hơn thì lên trước), tối đa {@link #MAX_RESULTS} mục.
     * Mỗi mục cắt nội dung còn tối đa {@link #MAX_BODY_IN_RESULT} ký tự.
     */
    public List<Item> search(String keywords) {
        List<String> tokens = new ArrayList<>();
        if (keywords != null) {
            for (String t : keywords.trim().split("\\s+")) {
                if (t.length() >= 2 && tokens.size() < 5) {
                    tokens.add(t.length() > 40 ? t.substring(0, 40) : t);
                }
            }
        }
        if (tokens.isEmpty()) {
            return List.of();
        }
        StringBuilder where = new StringBuilder();
        StringBuilder score = new StringBuilder();
        for (int i = 0; i < tokens.size(); i++) {
            String cond = "(lower(title) LIKE lower(:k" + i + ") ESCAPE '\\' OR lower(body) LIKE lower(:k" + i + ") ESCAPE '\\')";
            where.append(i == 0 ? "" : " OR ").append(cond);
            score.append(i == 0 ? "" : " + ").append("CASE WHEN ").append(cond).append(" THEN 1 ELSE 0 END");
        }
        JdbcClient.StatementSpec spec = jdbc.sql("SELECT id, title, body, updated_by, updated_at FROM knowledge_item WHERE "
                + where + " ORDER BY (" + score + ") DESC, updated_at DESC, id DESC LIMIT " + MAX_RESULTS);
        for (int i = 0; i < tokens.size(); i++) {
            String esc = tokens.get(i).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
            spec = spec.param("k" + i, "%" + esc + "%");
        }
        return spec.query((rs, i) -> {
            String body = rs.getString("body");
            if (body.length() > MAX_BODY_IN_RESULT) {
                body = body.substring(0, MAX_BODY_IN_RESULT);
            }
            return new Item(rs.getLong("id"), rs.getString("title"), body, rs.getString("updated_by"),
                    rs.getObject("updated_at", OffsetDateTime.class));
        }).list();
    }
}
