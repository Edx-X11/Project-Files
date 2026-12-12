package io.github.edxx11.rbi.weather;

import io.github.edxx11.rbi.util.Json;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Live weather from EDX Live Weather (github.com/Edx-X11/E_DX-s-weather-script): the same 48 places, data and
 * "My location" server as the VRChat board, the Windows app and the browser extension. Everything read from the
 * network is checked the same way the board checks it: text loses control and direction characters and is
 * length-capped, numbers must be real and sane, and unknown weather types become cloud.
 */
public final class Weather {

    /** Every place, refreshed every 30 minutes by a GitHub Action. */
    public static final URI PLACES = URI.create("https://edx-x11.github.io/E_DX-s-weather-script/weather.json");
    /** "My location": a Cloudflare Worker that works out the area from the IP address and stores nothing. */
    public static final URI HERE = URI.create("https://edx-weather.m-simpson-unix.workers.dev/");
    static final int MAX_CHARS = 256 * 1024;
    static final Set<String> ICONS = Set.of("clear", "cloud", "rain", "snow", "storm", "fog");

    private Weather() {
    }

    /** One day of the forecast. Temperatures are in °C and may be null when the source has none. */
    public record Day(String day, String desc, String icon, Double highC, Double lowC) {
    }

    /** A place's weather now. */
    public record Place(String name, String country, Double tempC, Double feelsC, Double humidity, Double windKph,
                        String desc, String icon, boolean isDay, Integer utcOffsetMin, Double highC, Double lowC,
                        List<Day> forecast) {

        public String title() {
            return country.isEmpty() ? name : name + ", " + country;
        }
    }

    /** The places, when they were updated, and the data credit. */
    public record Report(String updated, String source, List<Place> places) {
    }

    /** How rbi asks for a URL; tests answer without a network. */
    @FunctionalInterface
    public interface Fetcher {
        String get(URI uri) throws IOException, InterruptedException;
    }

    /** HTTPS GET with a 15 s limit, no redirects and a 256 KB cap, like the board. */
    public static Fetcher http(String userAgent) {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        return uri -> {
            HttpRequest req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(15))
                    .header("User-Agent", userAgent).header("Accept", "application/json").GET().build();
            HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (res.statusCode() != 200) throw new IOException(uri.getHost() + " answered " + res.statusCode());
            if (res.body().length() > MAX_CHARS) throw new IOException(uri.getHost() + " sent too much");
            return res.body();
        };
    }

    /** Reads weather.json, or the location server's answer (the same shape, with one place). */
    public static Report parse(String json) {
        if (json == null || json.length() > MAX_CHARS) throw new IllegalArgumentException("reply too large");
        if (!(Json.parse(json) instanceof Map<?, ?> m)) throw new IllegalArgumentException("not a weather list");
        List<Place> places = new ArrayList<>();
        if (m.get("cities") instanceof List<?> list) {
            for (Object o : list.subList(0, Math.min(list.size(), 48))) {
                Place p = place(o);
                if (p != null) places.add(p);
            }
        }
        if (places.isEmpty()) throw new IllegalArgumentException("no places in the weather list");
        return new Report(clean(m.get("updated"), 40), clean(m.get("source"), 80), List.copyOf(places));
    }

    static Place place(Object o) {
        if (!(o instanceof Map<?, ?> c)) return null;
        String name = clean(c.get("name"), 40);
        List<Day> days = new ArrayList<>();
        if (c.get("forecast") instanceof List<?> f) {
            for (Object d : f.subList(0, Math.min(f.size(), 3))) {
                if (d instanceof Map<?, ?> dm) {
                    days.add(new Day(clean(dm.get("day"), 3), clean(dm.get("desc"), 40), icon(dm.get("icon")),
                            num(dm.get("high_c")), num(dm.get("low_c"))));
                }
            }
        }
        Integer offset = c.get("utc_offset_min") instanceof Number n && n.doubleValue() == Math.rint(n.doubleValue())
                && Math.abs(n.doubleValue()) <= 900 ? n.intValue() : null;
        return new Place(name.isEmpty() ? "Unknown" : name, clean(c.get("country"), 3), num(c.get("temp_c")),
                num(c.get("feels_c")), num(c.get("humidity")), num(c.get("wind_kph")), clean(c.get("desc"), 40),
                icon(c.get("icon")), !Boolean.FALSE.equals(c.get("is_day")), offset, num(c.get("high_c")),
                num(c.get("low_c")), List.copyOf(days));
    }

    /** Control characters, zero-width and text-direction characters removed, then trimmed and capped. */
    static String clean(Object v, int max) {
        if (!(v instanceof String s)) return "";
        String t = s.replaceAll("[\\u0000-\\u001f\\u007f-\\u009f\\u200b-\\u200f\\u202a-\\u202e\\u2066-\\u2069]", "").strip();
        return t.length() > max ? t.substring(0, max) : t;
    }

    static Double num(Object v) {
        return v instanceof Number n && Double.isFinite(n.doubleValue()) && Math.abs(n.doubleValue()) < 10000 ? n.doubleValue() : null;
    }

    static String icon(Object v) {
        return v instanceof String s && ICONS.contains(s) ? s : "cloud";
    }

    /** The board's rule when there's no location: the place whose UTC offset is closest to this computer's. */
    public static int nearest(List<Place> places, int myOffsetMin) {
        int best = 0, bestDiff = Integer.MAX_VALUE, bestRaw = Integer.MAX_VALUE;
        for (int i = 0; i < places.size(); i++) {
            Integer o = places.get(i).utcOffsetMin();
            if (o == null) continue;
            int raw = Math.abs(o - myOffsetMin);
            int diff = raw % 1440;
            if (diff > 720) diff = 1440 - diff;
            if (diff < bestDiff || (diff == bestDiff && raw < bestRaw)) {
                best = i;
                bestDiff = diff;
                bestRaw = raw;
            }
        }
        return best;
    }

    /**
     * Finds a place by its number in the list (1 to 48) or its name: an exact name first, then a name that starts
     * with the words, then one that contains them.
     *
     * @throws IllegalArgumentException with a helpful message when nothing or several things match
     */
    public static Place find(List<Place> places, String query) {
        String q = query.strip().toLowerCase(Locale.ROOT);
        if (q.matches("\\d{1,2}")) {
            int n = Integer.parseInt(q);
            if (n >= 1 && n <= places.size()) return places.get(n - 1);
            throw new IllegalArgumentException("There are " + places.size() + " places: pick a number from 1 to " + places.size() + ".");
        }
        for (Place p : places) {
            if (p.name().toLowerCase(Locale.ROOT).equals(q) || p.title().toLowerCase(Locale.ROOT).equals(q)) return p;
        }
        for (String how : List.of("starts", "contains")) {
            List<Place> hits = new ArrayList<>();
            for (Place p : places) {
                String n = p.name().toLowerCase(Locale.ROOT);
                if (how.equals("starts") ? n.startsWith(q) : n.contains(q)) hits.add(p);
            }
            if (hits.size() == 1) return hits.getFirst();
            if (hits.size() > 1) {
                throw new IllegalArgumentException("\"" + query + "\" could be " + String.join(", ",
                        hits.stream().limit(6).map(Place::title).toList()) + (hits.size() > 6 ? " and more" : "") + ". Be more exact.");
            }
        }
        throw new IllegalArgumentException("No place called \"" + query + "\". See them all with: rbi weather --list");
    }

    /** A temperature as the board shows it: whole degrees, °C or °F, "--" when unknown. */
    public static String temp(Double c, boolean fahrenheit) {
        if (c == null) return "--";
        return Math.round(fahrenheit ? c * 9 / 5 + 32 : c) + "°";
    }

    public static String wind(Double kph, boolean fahrenheit) {
        if (kph == null) return "--";
        return fahrenheit ? Math.round(kph * 0.621371) + " mph" : Math.round(kph) + " km/h";
    }

    /** The board's colour for a kind of weather (clear skies at night are purple). */
    public static String colour(String icon, boolean isDay) {
        if (icon.equals("clear") && !isDay) return "8c6bc7";
        return switch (icon) {
            case "clear" -> "f0a359";
            case "rain" -> "6694d9";
            case "snow" -> "e0e6f5";
            case "storm" -> "c45478";
            case "fog" -> "b3aba8";
            default -> "9e8c99";
        };
    }
}
