package io.github.edxx11.rbi.util;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class JsonTest {

    @Test
    void roundTripsEveryType() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("text", "quote \" backslash \\ newline \n tab \t emoji 🐑 control \u0001");
        m.put("long", Long.MIN_VALUE);
        m.put("double", 1.5);
        m.put("yes", true);
        m.put("nothing", null);
        m.put("list", List.of(1L, "two", false));
        m.put("nested", Map.of("k", List.of()));
        Object back = Json.parse(Json.write(m));
        assertEquals(m.get("text"), ((Map<?, ?>) back).get("text"));
        assertEquals(Long.MIN_VALUE, ((Map<?, ?>) back).get("long"));
        assertEquals(1.5, ((Map<?, ?>) back).get("double"));
        assertEquals(Arrays.asList(1L, "two", false), ((Map<?, ?>) back).get("list"));
        assertTrue(((Map<?, ?>) back).containsKey("nothing"));
        assertNull(((Map<?, ?>) back).get("nothing"));
    }

    @Test
    void keepsKeyOrder() {
        Map<?, ?> m = (Map<?, ?>) Json.parse("{\"b\":1,\"a\":2,\"c\":3}");
        assertEquals(List.of("b", "a", "c"), List.copyOf(m.keySet()));
    }

    @Test
    void readsEscapesAndNumbers() {
        assertEquals("A\u00e9/", Json.parse("\"\\u0041\\u00e9\\/\""));
        assertEquals(-12L, Json.parse("-12"));
        assertEquals(2.5e3, Json.parse("2.5e3"));
        assertEquals(1e30, Json.parse("1000000000000000000000000000000"));
    }

    @Test
    void refusesBrokenJsonWithAPosition() {
        for (String bad : List.of("", "{", "[1,]", "{\"a\" 1}", "tru", "\"open", "1 2", "{\"a\":01x}", "\"\\q\"", "-")) {
            Json.JsonException e = assertThrows(Json.JsonException.class, () -> Json.parse(bad), bad);
            assertTrue(e.getMessage().contains("character"), e.getMessage());
        }
    }

    @Test
    void refusesVeryDeepNesting() {
        String deep = "[".repeat(5000) + "]".repeat(5000);
        assertThrows(Json.JsonException.class, () -> Json.parse(deep));
    }

    @Test
    void nanIsWrittenAsNull() {
        assertEquals("null\n", Json.write(Double.NaN));
    }

    @Test
    void sizesAreReadable() {
        assertEquals("512 B", Sizes.human(512));
        assertEquals("1.5 KB", Sizes.human(1536));
        assertEquals("10 MB", Sizes.human(10L * 1024 * 1024));
    }
}
