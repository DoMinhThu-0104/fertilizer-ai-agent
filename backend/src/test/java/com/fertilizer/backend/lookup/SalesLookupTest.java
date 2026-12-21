package com.fertilizer.backend.lookup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/** Cần PostgreSQL đang chạy. Mỗi test chạy trong giao dịch và được hoàn tác. */
@SpringBootTest
@Transactional
class SalesLookupTest {

    @Autowired LookupService lookup;
    @Autowired DataSource dataSource;

    private String tag() {
        return "zq" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private void product(String name, String form, Integer organic, Long tonPrice, String crops) {
        JdbcClient.create(dataSource).sql("""
                INSERT INTO product (name, unit, price_vnd, stock_qty, form, organic_pct, kg_per_unit, price_per_ton_vnd, suitable_crops)
                VALUES (:n, 'bao 25kg', 100000, 10, :f, :o, 25, :t, :c)
                """).param("n", name).param("f", form).param("o", organic).param("t", tonPrice).param("c", crops).update();
    }

    @Test
    void findsProductTypedWithoutAccentsAndPrefersAllWords() {
        String t = tag();
        product("Phân gà nguyên chất viên " + t, "viên", 60, 6600000L, "cà phê");
        product("Phân gà ủ tro trấu " + t, "bột", 25, 3600000L, "cà phê");

        var viên = lookup.findProducts("phan ga vien " + t);
        assertEquals(1, viên.size());
        assertTrue(viên.get(0).name().startsWith("Phân gà nguyên chất viên"));
        assertEquals(2, lookup.findProducts("phân gà " + t).size());
    }

    @Test
    void tonPriceFallsBackToBagWeight() {
        String t = tag();
        product("Hữu cơ thử " + t, "bột", null, null, null);
        var p = lookup.findProducts(t).get(0);
        assertNull(p.pricePerTonVnd());
        assertEquals(4000000L, p.tonPrice());
    }

    @Test
    void zoneMatchesMostSpecificKeyword() {
        String t = tag();
        var db = JdbcClient.create(dataSource);
        db.sql("INSERT INTO delivery_zone (name, keywords, surcharge_vnd_per_ton) VALUES (:n, :k, 0)")
                .param("n", "Tỉnh " + t).param("k", "tinh" + t).update();
        db.sql("INSERT INTO delivery_zone (name, keywords, surcharge_vnd_per_ton) VALUES (:n, :k, 50000)")
                .param("n", "Xã " + t).param("k", "xã long giao " + t).update();

        assertEquals("Xã " + t, lookup.zoneFor("Nhà em ở Xa Long Giao " + t + ", tinh" + t).orElseThrow().name());
        assertEquals("Tỉnh " + t, lookup.zoneFor("tinh" + t).orElseThrow().name());
        assertTrue(lookup.zoneFor("nơi không có " + t + "zz").isEmpty());
    }

    @Test
    void needIsMergedNotOverwritten() {
        String page = "P-" + UUID.randomUUID();
        String sender = "U-" + UUID.randomUUID();
        lookup.saveNeed(page, sender, new LookupService.Need("cà phê", null, null, null, null));
        var n = lookup.saveNeed(page, sender, new LookupService.Need(null, "Cẩm Mỹ", "3 tấn", null, null));
        assertEquals("cà phê", n.crop());
        assertEquals("Cẩm Mỹ", n.location());
        assertEquals("3 tấn", n.quantity());
    }
}
