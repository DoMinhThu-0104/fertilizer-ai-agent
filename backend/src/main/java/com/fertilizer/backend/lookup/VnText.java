package com.fertilizer.backend.lookup;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Chuẩn hóa tiếng Việt để khớp cả khi khách gõ không dấu ("phan ga vien" khớp "Phân gà viên"). */
final class VnText {

    /** Từ quá chung, bỏ khi tìm sản phẩm. Không bỏ "co" vì trùng "cơ" trong "hữu cơ". */
    private static final Set<String> STOP = Set.of("phan", "bon", "loai", "cho", "mua", "gia", "bao", "nhieu",
            "con", "khong", "minh", "shop", "em", "anh", "chi", "a", "oi", "voi", "la", "the", "nao", "1", "mot");

    private VnText() {}

    static String fold(String s) {
        if (s == null) {
            return "";
        }
        String n = Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('đ', 'd');
        return n.replaceAll("[^a-z0-9%.,\\- ]", " ").replaceAll("\\s+", " ").trim();
    }

    /** Chỉ giữ chữ và số, cách nhau một dấu cách: dùng để so khớp nguyên từ. */
    static String words(String s) {
        return fold(s).replaceAll("[^a-z0-9]+", " ").trim();
    }

    /** Các từ khóa có nghĩa, tối đa 6 từ. */
    static List<String> tokens(String s) {
        List<String> out = new ArrayList<>();
        for (String t : fold(s).split("[ ,]+")) {
            if (!t.isBlank() && !STOP.contains(t) && out.size() < 6) {
                out.add(t);
            }
        }
        return out;
    }

    static String clip(Object o, int max) {
        if (o == null) {
            return null;
        }
        String s = o.toString().replaceAll("\\s+", " ").trim();
        if (s.isEmpty()) {
            return null;
        }
        return s.length() > max ? s.substring(0, max) : s;
    }
}
