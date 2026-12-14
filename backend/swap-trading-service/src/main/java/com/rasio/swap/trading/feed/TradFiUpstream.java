package com.rasio.swap.trading.feed;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.alibaba.fastjson.parser.Feature;

import java.io.IOException;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiPredicate;

/** Reference feeds only; no queue or caller-runs fallback. */
final class TradFiUpstream {
    // ponytail: fixed per-process limit; revisit only if measured contention warrants separate budgets.
    private static final ThreadPoolExecutor WORKERS = new ThreadPoolExecutor(0, 3, 30, TimeUnit.SECONDS,
            new SynchronousQueue<>(), job -> {
                Thread thread = new Thread(job, "tradfi-reference");
                thread.setDaemon(true);
                return thread;
            });

    static long deadline() { return System.nanoTime() + TimeUnit.SECONDS.toNanos(5); }

    static Future<?> refresh(long deadline, Slot<?> slot) { return refresh(deadline, slot, null); }

    // An admitted worker can take one follow-up without queuing another job.
    static Future<?> refresh(long deadline, Slot<?> slot, Slot<?> followUp) {
        if (System.nanoTime() - deadline >= 0 || !slot.reserve()) return null;
        try {
            return WORKERS.submit(() -> {
                slot.loadReserved(deadline);
                if (followUp != null && System.nanoTime() - deadline < 0 && followUp.reserve()) {
                    followUp.loadReserved(deadline);
                }
            });
        } catch (RejectedExecutionException e) {
            slot.release();
            return null;
        }
    }

    // Wait only for work admitted for this caller. Late results can still warm the cache.
    static void await(long deadline, Future<?>... reads) {
        for (Future<?> read : reads) {
            if (read == null) continue;
            long remaining = deadline - System.nanoTime();
            if (remaining <= 0) return;
            try {
                read.get(remaining, TimeUnit.NANOSECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (TimeoutException e) {
                return;
            } catch (ExecutionException e) {
                // An independent part may still be available.
            }
        }
    }

    static JSONObject get(String url, int maxBytes) throws IOException {
        return JSON.parseObject(VenueFeeds.get(url, maxBytes, false, 1_200, 1_200),
                Feature.DisableSpecialKeyDetect, Feature.SafeMode);
    }

    static boolean channel(JSONObject data, String name) {
        return data != null && "ok".equals(data.get("status")) && (name == null || name.equals(data.get("ch")));
    }

    static String klineChannel(String contract, String period) { return "market." + contract + ".kline." + period; }

    static final class Slot<T> {
        private final AtomicBoolean loading = new AtomicBoolean();
        private final long refreshMs;
        private final Callable<T> read;
        private final BiPredicate<T, T> replace;
        private volatile long retryAt;
        private volatile T value;

        Slot(long refreshMs, Callable<T> read, BiPredicate<T, T> replace) {
            this.refreshMs = refreshMs;
            this.read = read;
            this.replace = replace;
        }

        T value() { return value; }

        private boolean reserve() {
            if (System.currentTimeMillis() < retryAt || !loading.compareAndSet(false, true)) return false;
            if (System.currentTimeMillis() >= retryAt) return true;
            release();
            return false;
        }

        private void release() { loading.set(false); }

        private void loadReserved(long deadline) {
            try {
                if (System.nanoTime() - deadline < 0 && !Thread.currentThread().isInterrupted()) load();
            } finally {
                release();
            }
        }

        private void load() {
            long delay = 10_000;
            try {
                T next = read.call();
                if (next != null) {
                    if (value == null || replace.test(next, value)) value = next;
                    delay = refreshMs;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                // Keep the last valid value on upstream or parse failure.
            } finally {
                retryAt = System.currentTimeMillis() + delay;
            }
        }
    }
}
