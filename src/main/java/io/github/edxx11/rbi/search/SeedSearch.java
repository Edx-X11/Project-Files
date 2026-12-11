package io.github.edxx11.rbi.search;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

/** Checks many seeds against filters, on every CPU core. */
public final class SeedSearch {

    private final List<Filter> filters;
    private final SearchContext context;

    public SeedSearch(List<Filter> filters, SearchContext context) {
        if (filters == null || filters.isEmpty()) {
            throw new IllegalArgumentException("Give at least one filter (--require).\n" + FilterParser.HELP);
        }
        // cheapest first: most seeds fail early, so the expensive checks rarely run
        this.filters = filters.stream().sorted(Comparator.comparingDouble(Filter::cost)).toList();
        this.context = context;
    }

    /** One seed that matched, with what each filter found. */
    public record Match(long seed, List<String> details) {
        public Match {
            details = List.copyOf(details);
        }
    }

    /** What a search found. */
    public record Result(List<Match> matches, long checked, Duration took) {
        public Result {
            matches = List.copyOf(matches);
        }

        public double seedsPerSecond() {
            double s = Math.max(took.toNanos(), 1) / 1e9;
            return checked / s;
        }
    }

    /** Checks one seed. */
    public Optional<Match> check(long seed) {
        List<String> details = new ArrayList<>(filters.size());
        for (Filter f : filters) {
            Optional<String> hit = f.test(seed, context);
            if (hit.isEmpty()) {
                return Optional.empty();
            }
            details.add(hit.get());
        }
        return Optional.of(new Match(seed, details));
    }

    /**
     * Runs the search and stops after {@code maxResults} matches. Results come in the source's order
     * whichever thread finds them, so the same search always gives the same answer.
     */
    public Result run(SeedSource source, int maxResults) {
        if (maxResults < 1) {
            throw new IllegalArgumentException("max results must be at least 1");
        }
        long start = System.nanoTime();
        AtomicLong checked = new AtomicLong();
        List<Match> matches = source.seeds()
                .parallel()
                .mapToObj(seed -> {
                    checked.incrementAndGet();
                    return check(seed);
                })
                .flatMap(Optional::stream)
                .limit(maxResults)
                .toList();
        return new Result(matches, checked.get(), Duration.ofNanos(System.nanoTime() - start));
    }

    public List<Filter> filters() {
        return filters;
    }
}
