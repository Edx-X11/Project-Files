package io.github.edxx11.rbi.update;

import java.net.URI;
import java.time.Instant;

/** One published release: what the updater needs to know about it. */
public record Release(Version version, String tag, URI jar, URI checksum, URI page, Instant published) {
}
