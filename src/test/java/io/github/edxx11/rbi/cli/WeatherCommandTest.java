package io.github.edxx11.rbi.cli;

import io.github.edxx11.rbi.util.Json;
import io.github.edxx11.rbi.weather.Weather;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.*;

class WeatherCommandTest {

    static final String PLACES = """
            {"updated": "12 Dec 01:30 UTC", "source": "Weather data by Open-Meteo.com", "cities": [
              {"name": "Glasgow", "country": "GB", "temp_c": 6.2, "feels_c": 3.1, "humidity": 89, "wind_kph": 22.4,
               "desc": "Light rain", "icon": "rain", "is_day": false, "utc_offset_min": 0, "high_c": 8, "low_c": 3,
               "forecast": [{"day": "Sat", "desc": "Overcast", "icon": "cloud", "high_c": 7, "low_c": 2},
                            {"day": "Sun", "desc": "Thunderstorm", "icon": "storm", "high_c": 9, "low_c": 5},
                            {"day": "Mon", "desc": "Light snow", "icon": "snow", "high_c": 3, "low_c": -1}]},
              {"name": "New York", "country": "US", "temp_c": -2, "icon": "snow", "desc": "Snow", "utc_offset_min": -300},
              {"name": "Newcastle", "country": "AU", "temp_c": 24, "icon": "clear", "desc": "Clear sky", "utc_offset_min": 660},
              {"name": "Tokyo\\u202e evil", "country": "JP", "temp_c": 1e9, "icon": "lava", "utc_offset_min": 540}
            ]}""";
    static final String HERE = """
            {"cities": [{"name": "Partick", "country": "GB", "temp_c": 5, "desc": "Fog", "icon": "fog", "utc_offset_min": 0}]}""";
    static final Instant NOW = Instant.parse("2026-12-12T01:30:00Z");

    private static String run(boolean hereWorks, String... args) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        PrintStream ps = new PrintStream(out, true, StandardCharsets.UTF_8);
        Weather.Fetcher fetch = (URI u) -> {
            if (u.equals(Weather.PLACES)) return PLACES;
            if (u.equals(Weather.HERE) && hereWorks) return HERE;
            throw new IOException("offline");
        };
        TimeZone before = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/London"));
        try {
            assertEquals(0, new WeatherCommand(fetch, () -> NOW).run(List.of(args), new Console(ps, ps, false)));
        } finally {
            TimeZone.setDefault(before);
        }
        return out.toString(StandardCharsets.UTF_8);
    }

    @Test
    void namedPlaceShowsTheBoard() throws Exception {
        String out = run(true, "glasgow");
        assertTrue(out.contains("Glasgow, GB   Local time 01:30"), out);
        assertTrue(out.contains("6°  Light rain"), out);
        assertTrue(out.contains("H 8°   L 3°   Feels 3°   Humidity 89%   Wind 22 km/h"), out);
        assertTrue(out.contains("Sun  9° / 5°"), out);
        assertTrue(out.contains("Thunderstorm"), out);
        assertTrue(out.contains("Updated 12 Dec 01:30 UTC. Weather data by Open-Meteo.com"), out);
    }

    @Test
    void namesWithSpacesAndNumbersWork() throws Exception {
        assertTrue(run(true, "new", "york").contains("New York, US"));
        assertTrue(run(true, "3").contains("Newcastle, AU"));
    }

    @Test
    void fahrenheitConvertsTemperaturesAndWind() throws Exception {
        String out = run(true, "Glasgow", "--fahrenheit");
        assertTrue(out.contains("43°  Light rain"), out);
        assertTrue(out.contains("Wind 14 mph"), out);
    }

    @Test
    void noPlaceMeansTheOneInYourTimeZone() throws Exception {
        String out = run(true);
        assertTrue(out.contains("Glasgow, GB"), out);
        assertTrue(out.contains("The place in your time zone"), out);
    }

    @Test
    void hereAsksTheLocationServerAndFallsBackWithoutIt() throws Exception {
        String found = run(true, "here");
        assertTrue(found.contains("Partick, GB"), found);
        assertTrue(found.contains("Nothing is stored"), found);
        String offline = run(false, "here");
        assertTrue(offline.contains("Glasgow, GB"), offline);
        assertTrue(offline.contains("Couldn't find your location"), offline);
    }

    @Test
    void listShowsEveryPlace() throws Exception {
        String out = run(true, "--list");
        for (String p : List.of("Glasgow, GB", "New York, US", "Newcastle, AU")) assertTrue(out.contains(p), out);
    }

    @Test
    void ambiguousAndUnknownNamesExplainThemselves() {
        UsageException two = assertThrows(UsageException.class, () -> run(true, "new"));
        assertTrue(two.getMessage().contains("New York, US") && two.getMessage().contains("Newcastle, AU"), two.getMessage());
        UsageException none = assertThrows(UsageException.class, () -> run(true, "Atlantis"));
        assertTrue(none.getMessage().contains("rbi weather --list"), none.getMessage());
    }

    @Test
    void jsonIsTheCheckedData() throws Exception {
        Object o = Json.parse(run(true, "Glasgow", "--json"));
        assertTrue(o instanceof Map<?, ?>);
        Map<?, ?> m = (Map<?, ?>) o;
        assertEquals("Glasgow", m.get("name"));
        assertEquals(3, ((List<?>) m.get("forecast")).size());
    }

    @Test
    void badDataIsCleanedLikeTheBoard() {
        Weather.Place tokyo = Weather.parse(PLACES).places().get(3);
        assertEquals("Tokyo evil", tokyo.name(), "text-direction characters are removed");
        assertNull(tokyo.tempC(), "absurd numbers are dropped");
        assertEquals("cloud", tokyo.icon(), "unknown weather becomes cloud");
        assertEquals("--", Weather.temp(tokyo.tempC(), false));
        assertEquals("8c6bc7", Weather.colour("clear", false), "clear nights are purple");
    }

    @Test
    void offlineIsAClearError() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        PrintStream ps = new PrintStream(out, true, StandardCharsets.UTF_8);
        int code = new WeatherCommand(u -> { throw new IOException("no route to host"); }, () -> NOW)
                .run(List.of(), new Console(ps, ps, false));
        assertEquals(1, code);
        assertTrue(out.toString(StandardCharsets.UTF_8).contains("Couldn't get the weather: no route to host"));
    }
}
