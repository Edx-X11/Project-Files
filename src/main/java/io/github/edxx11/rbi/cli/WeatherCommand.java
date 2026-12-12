package io.github.edxx11.rbi.cli;

import io.github.edxx11.rbi.Rbi;
import io.github.edxx11.rbi.util.Json;
import io.github.edxx11.rbi.weather.Weather;
import io.github.edxx11.rbi.weather.Weather.Day;
import io.github.edxx11.rbi.weather.Weather.Place;
import io.github.edxx11.rbi.weather.Weather.Report;

import java.io.IOException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/** {@code rbi weather}: the EDX Live Weather board, in the terminal. */
public final class WeatherCommand implements Command {

    private final Weather.Fetcher fetcher;
    private final Supplier<Instant> clock;

    public WeatherCommand() {
        this(Weather.http("rbi/" + Rbi.VERSION + " (+https://github.com/Edx-X11/rbi)"), Instant::now);
    }

    WeatherCommand(Weather.Fetcher fetcher, Supplier<Instant> clock) {
        this.fetcher = fetcher;
        this.clock = clock;
    }

    @Override
    public String name() {
        return "weather";
    }

    @Override
    public String summary() {
        return "Show live weather for 48 places, or where you are (the EDX Live Weather board)";
    }

    @Override
    public String help() {
        return """
                rbi weather [place | here] [--fahrenheit] [--list] [--json]

                Live weather from EDX Live Weather, the board from E_DX's VRChat worlds: now, today's high and
                low, the local time and a 3-day forecast, in the board's colours.

                  rbi weather              the place in your time zone (no location lookup)
                  rbi weather Tokyo        a place by name (or the start of one), or its number from --list
                  rbi weather here         your area, worked out from your IP address by the weather server
                  --fahrenheit             °F and mph instead of °C and km/h
                  --list                   every place, with its weather now
                  --json                   the weather as JSON, for scripts

                The 48 places cover every time zone and refresh every 30 minutes. "here" asks E_DX's weather
                server, which sees your IP address like any website and stores nothing. Weather data by
                Open-Meteo.com (CC BY 4.0).
                """;
    }

    @Override
    public int run(List<String> raw, Console c) throws Exception {
        Args a = Args.parse(raw, Set.of(), Set.of("fahrenheit", "list", "json", "here"));
        boolean f = a.flag("fahrenheit");
        String query = String.join(" ", a.positional()).strip();
        boolean here = a.flag("here") || query.equalsIgnoreCase("here") || query.equalsIgnoreCase("me");
        if (here && a.flag("list")) throw new UsageException("--list shows every place; leave out \"here\".");
        if (a.flag("list") && !query.isEmpty()) throw new UsageException("--list shows every place; leave out the place.");

        Report all;
        try {
            all = Weather.parse(fetcher.get(Weather.PLACES));
        } catch (IOException | IllegalArgumentException e) {
            c.error("Couldn't get the weather: " + message(e) + ". Check your internet connection and try again.");
            return 1;
        }

        if (a.flag("list")) {
            if (a.flag("json")) {
                c.out().print(Json.write(json(all.places())));
                return 0;
            }
            list(all, f, c);
            return 0;
        }

        Place p;
        String note = "";
        if (here) {
            try {
                p = Weather.parse(fetcher.get(Weather.HERE)).places().getFirst();
                note = "Your area, worked out from your IP address by the weather server. Nothing is stored.";
            } catch (IOException | IllegalArgumentException e) {
                p = all.places().get(Weather.nearest(all.places(), myOffset()));
                note = "Couldn't find your location (" + message(e) + "), so this is the place in your time zone.";
            }
        } else if (query.isEmpty()) {
            p = all.places().get(Weather.nearest(all.places(), myOffset()));
            note = "The place in your time zone. Try: rbi weather <place>, rbi weather here, or rbi weather --list";
        } else {
            try {
                p = Weather.find(all.places(), query);
            } catch (IllegalArgumentException e) {
                throw new UsageException(e.getMessage());
            }
        }

        if (a.flag("json")) {
            c.out().print(Json.write(json(List.of(p)).getFirst()));
            return 0;
        }
        card(p, all, f, note, c);
        return 0;
    }

    private void card(Place p, Report all, boolean f, String note, Console c) {
        String bar = c.hex(Weather.colour(p.icon(), p.isDay()), "▌");
        List<String> lines = new ArrayList<>();
        lines.add(c.heading2(p.title()) + localTime(p).map(t -> c.dim("   Local time " + t)).orElse(""));
        lines.add(c.bold(Weather.temp(p.tempC(), f)) + "  " + c.hex("e7a3ad", p.desc().isEmpty() ? "--" : p.desc()));
        lines.add("H " + Weather.temp(p.highC(), f) + "   L " + Weather.temp(p.lowC(), f)
                + c.dim("   Feels " + Weather.temp(p.feelsC(), f) + "   Humidity "
                + (p.humidity() == null ? "--" : Math.round(p.humidity()) + "%") + "   Wind " + Weather.wind(p.windKph(), f)));
        if (!p.forecast().isEmpty()) {
            lines.add("");
            for (Day d : p.forecast()) {
                String temps = String.format("%-11s", Weather.temp(d.highC(), f) + " / " + Weather.temp(d.lowC(), f));
                lines.add(c.hex(Weather.colour(d.icon(), true), "■") + " " + c.hex("e7a3ad", String.format("%-3s", d.day()))
                        + "  " + temps + c.dim(d.desc()));
            }
        }
        c.println();
        for (String l : lines) c.println((" " + bar + " " + l).stripTrailing());
        c.println();
        if (!note.isEmpty()) c.println(" " + c.dim(note));
        c.println(" " + c.dim((all.updated().isEmpty() ? "" : "Updated " + all.updated() + ". ") + "Weather data by Open-Meteo.com"));
    }

    private void list(Report all, boolean f, Console c) {
        List<List<String>> rows = new ArrayList<>();
        int n = 1;
        for (Place p : all.places()) {
            rows.add(List.of(String.valueOf(n++), p.title(), Weather.temp(p.tempC(), f), p.desc(),
                    Weather.temp(p.highC(), f) + " / " + Weather.temp(p.lowC(), f), localTime(p).orElse("")));
        }
        c.table(List.of("#", "Place", "Now", "Weather", "High / low", "Local time"), rows, 0, 2);
        c.println(c.dim((all.updated().isEmpty() ? "" : "Updated " + all.updated() + ". ") + "Weather data by Open-Meteo.com"));
    }

    private java.util.Optional<String> localTime(Place p) {
        if (p.utcOffsetMin() == null) return java.util.Optional.empty();
        ZonedDateTime t = clock.get().atZone(ZoneOffset.UTC).plusMinutes(p.utcOffsetMin());
        return java.util.Optional.of(String.format(Locale.ROOT, "%02d:%02d", t.getHour(), t.getMinute()));
    }

    private int myOffset() {
        return java.util.TimeZone.getDefault().getOffset(clock.get().toEpochMilli()) / 60000;
    }

    private static List<Map<String, Object>> json(List<Place> places) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Place p : places) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", p.name());
            m.put("country", p.country());
            m.put("temp_c", p.tempC());
            m.put("feels_c", p.feelsC());
            m.put("humidity", p.humidity());
            m.put("wind_kph", p.windKph());
            m.put("desc", p.desc());
            m.put("icon", p.icon());
            m.put("is_day", p.isDay());
            m.put("utc_offset_min", p.utcOffsetMin());
            m.put("high_c", p.highC());
            m.put("low_c", p.lowC());
            List<Map<String, Object>> days = new ArrayList<>();
            for (Day d : p.forecast()) {
                Map<String, Object> dm = new LinkedHashMap<>();
                dm.put("day", d.day());
                dm.put("desc", d.desc());
                dm.put("icon", d.icon());
                dm.put("high_c", d.highC());
                dm.put("low_c", d.lowC());
                days.add(dm);
            }
            m.put("forecast", days);
            out.add(m);
        }
        return out;
    }

    private static String message(Exception e) {
        String m = e.getMessage();
        return m == null || m.isBlank() ? e.getClass().getSimpleName() : m;
    }
}
