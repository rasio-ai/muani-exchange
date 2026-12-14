package com.rasio.swap.trading.engine;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.BitSet;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * swaphours: weekly trading schedule of a CFD contract, in UTC. Format (case-insensitive, ';' separated, optional
 * trailing "UTC"):
 * <pre>
 *   MON-FRI 00:05-23:55; break 21:59-22:05 UTC
 *   SUN 22:05-24:00; MON-THU 00:00-24:00; FRI 00:00-21:55; break 21:59-22:05 UTC
 * </pre>
 * A session is {@code DAYS HH:MM-HH:MM} (days: MON..SUN, a range "MON-FRI" (may wrap, "FRI-MON"), or a list
 * "MON,WED"); start inclusive, end exclusive, end may be 24:00. {@code break HH:MM-HH:MM} closes that window on
 * every day. Sessions that touch across midnight (SUN ..24:00 and MON 00:00..) are one continuous session.
 * The week is a bit per minute (10080), so every boundary is exact. null / blank = no schedule = always open (crypto).
 * ponytail: fixed UTC, no DST and no holidays; add a holiday list / tz when a real broker calendar is needed.
 */
public final class TradingHours {
    static final int WEEK = 7 * 1440;
    private static final Pattern SESSION = Pattern.compile("([A-Z]{3}(?:-[A-Z]{3})?(?:,[A-Z]{3}(?:-[A-Z]{3})?)*)\\s+(\\d{2}):(\\d{2})-(\\d{2}):(\\d{2})");
    private static final Pattern BREAK = Pattern.compile("BREAK\\s+(\\d{2}):(\\d{2})-(\\d{2}):(\\d{2})");
    private static final String[] DAYS = {"MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN"};
    private static final DateTimeFormatter LABEL = DateTimeFormatter.ofPattern("EEE HH:mm 'UTC'", Locale.ENGLISH).withZone(ZoneOffset.UTC);
    /** A schedule that does not parse: never open (fail closed: no new opens, closes still allowed). */
    static final TradingHours MALFORMED = new TradingHours(new BitSet(WEEK));
    private static final Map<String, TradingHours> CACHE = new ConcurrentHashMap<>();

    private final BitSet open; // minute of week, Monday 00:00 = 0

    private TradingHours(BitSet open) { this.open = open; }

    /** Parses a schedule; throws IllegalArgumentException with the bad part. */
    public static TradingHours parse(String spec) {
        if (spec == null || spec.trim().isEmpty()) throw new IllegalArgumentException("empty schedule");
        String s = spec.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (s.endsWith(" UTC")) s = s.substring(0, s.length() - 4).trim();
        BitSet open = new BitSet(WEEK);
        BitSet closed = new BitSet(WEEK);
        boolean session = false;
        for (String raw : s.split(";")) {
            String part = raw.trim();
            if (part.isEmpty()) continue;
            Matcher b = BREAK.matcher(part);
            Matcher m = SESSION.matcher(part);
            if (b.matches()) {
                int from = minute(b.group(1), b.group(2), false, part), to = minute(b.group(3), b.group(4), true, part);
                if (from >= to) throw new IllegalArgumentException("break must end after it starts: " + part);
                for (int d = 0; d < 7; d++) closed.set(d * 1440 + from, d * 1440 + to);
            } else if (m.matches()) {
                int from = minute(m.group(2), m.group(3), false, part), to = minute(m.group(4), m.group(5), true, part);
                if (from >= to) throw new IllegalArgumentException("session must end after it starts: " + part);
                BitSet ds = days(m.group(1), part);
                for (int d = ds.nextSetBit(0); d >= 0; d = ds.nextSetBit(d + 1)) open.set(d * 1440 + from, d * 1440 + to);
                session = true;
            } else {
                throw new IllegalArgumentException("bad schedule part: " + part);
            }
        }
        if (!session) throw new IllegalArgumentException("no session: " + spec);
        open.andNot(closed);
        return new TradingHours(open);
    }

    private static int minute(String hh, String mm, boolean end, String part) {
        int h = Integer.parseInt(hh), m = Integer.parseInt(mm);
        if (m > 59 || h > 24 || (h == 24 && (m != 0 || !end))) throw new IllegalArgumentException("bad time: " + part);
        return h * 60 + m;
    }

    /** "MON-FRI", "FRI-MON" (wraps), "MON,WED-THU" to day indexes 0 = Monday .. 6 = Sunday. */
    private static BitSet days(String list, String part) {
        BitSet out = new BitSet(7);
        for (String item : list.split(",")) {
            String[] r = item.split("-");
            int a = day(r[0], part), z = r.length == 2 ? day(r[1], part) : a;
            for (int d = a; ; d = (d + 1) % 7) { out.set(d); if (d == z) break; }
        }
        return out;
    }

    private static int day(String d, String part) {
        for (int i = 0; i < 7; i++) if (DAYS[i].equals(d)) return i;
        throw new IllegalArgumentException("bad day " + d + ": " + part);
    }

    /** Cached parse; null for no schedule (always open); MALFORMED when it does not parse. */
    public static TradingHours of(String spec) {
        if (spec == null || spec.trim().isEmpty()) return null;
        return CACHE.computeIfAbsent(spec, k -> {
            try { return parse(k); } catch (IllegalArgumentException e) { return MALFORMED; }
        });
    }

    public static boolean isOpen(String spec, long epochMs) {
        TradingHours h = of(spec);
        return h == null || h.isOpen(Instant.ofEpochMilli(epochMs));
    }

    static int minuteOfWeek(Instant t) {
        ZonedDateTime z = t.atZone(ZoneOffset.UTC);
        return (z.getDayOfWeek().getValue() - 1) * 1440 + z.getHour() * 60 + z.getMinute();
    }

    public boolean isOpen(Instant t) { return open.get(minuteOfWeek(t)); }

    /** The next instant after {@code t} where the market opens; null when it never changes (always or never open). */
    public Instant nextOpen(Instant t) { return next(t, true); }

    /** The next instant after {@code t} where the market closes; null when it never changes. */
    public Instant nextClose(Instant t) { return next(t, false); }

    private Instant next(Instant t, boolean toOpen) {
        int m0 = minuteOfWeek(t);
        Instant base = t.truncatedTo(ChronoUnit.MINUTES);
        for (int k = 1; k <= WEEK; k++) {
            int m = (m0 + k) % WEEK, prev = (m0 + k - 1) % WEEK;
            if (open.get(m) == toOpen && open.get(prev) != toOpen) return base.plus(k, ChronoUnit.MINUTES);
        }
        return null;
    }

    /** "Mon 00:05 UTC", the label used in the market-closed message. */
    public static String label(Instant t) { return t == null ? "-" : LABEL.format(t); }
}
