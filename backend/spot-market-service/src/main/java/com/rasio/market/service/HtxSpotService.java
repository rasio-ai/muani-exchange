package com.rasio.market.service;

import com.rasio.exchange.core.service.ExchangeCoinService;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.rasio.exchange.core.entity.ExchangeCoin;
import lombok.extern.slf4j.Slf4j;
import org.apache.http.HttpEntity;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.config.ConnectionConfig;
import org.apache.http.config.MessageConstraints;
import org.apache.http.conn.ConnectTimeoutException;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import javax.annotation.PreDestroy;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;

@Slf4j
@Service
public class HtxSpotService implements AutoCloseable {
    private static final String ORIGIN = "https://api-aws.huobi.pro";
    private static final Pattern SYMBOL = Pattern.compile("[A-Za-z0-9]{1,20}/[A-Za-z0-9]{1,20}");
    private static final int LIMIT = 20;
    private static final int CACHE_LIMIT = 32;
    private static final int MAX_BODY_BYTES = 128 * 1024;
    private static final int MAX_TICKER_BYTES = 512 * 1024;
    private static final String TICKERS_URL = ORIGIN + "/market/tickers";
    private volatile JsonNode marketTickers;
    private volatile long lastTickerAttempt;
    private static final int IO_TIMEOUT_MS = 1_500;
    private static final long CACHE_TTL_NS = TimeUnit.SECONDS.toNanos(2);
    private static final long REFRESH_INTERVAL_NS = TimeUnit.MILLISECONDS.toNanos(500);
    private static final long MAX_BOOK_AGE_MS = 60_000;
    private static final long FUTURE_SKEW_MS = 5_000;
    private static final long MIN_EPOCH_MS = 1_000_000_000_000L;
    private static final int HISTORY_LIMIT = 300;
    private static final int HISTORY_FETCH_LIMIT = 600;
    private static final int HISTORY_CACHE_LIMIT = 8;
    private static final long HISTORY_TTL_NS = TimeUnit.SECONDS.toNanos(5);
    private static final long HISTORY_REFRESH_INTERVAL_NS = TimeUnit.SECONDS.toNanos(1);
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS, DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    @Value("${tm.feed.htx-spot.enabled:true}")
    private boolean enabled = true;

    private final ExchangeCoinService coins;
    private final CloseableHttpClient client = newClient();
    // History cannot take the connection or the worker used by the book/trade snapshot.
    private final CloseableHttpClient historyClient = newClient();

    private static CloseableHttpClient newClient() {
        return HttpClients.custom()
                .disableRedirectHandling().disableAutomaticRetries().disableCookieManagement()
                .setMaxConnTotal(1)
                .setDefaultConnectionConfig(ConnectionConfig.custom().setMessageConstraints(
                        MessageConstraints.custom().setMaxHeaderCount(64).setMaxLineLength(4096).build()).build())
                .setDefaultRequestConfig(RequestConfig.custom().setConnectTimeout(IO_TIMEOUT_MS)
                        .setSocketTimeout(IO_TIMEOUT_MS).setConnectionRequestTimeout(IO_TIMEOUT_MS)
                        .setAuthenticationEnabled(false).build())
                .build();
    }

    private static ExecutorService singleWorker(String name) {
        return new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS, new SynchronousQueue<>(), task -> {
            Thread thread = new Thread(task, name);
            thread.setDaemon(true);
            return thread;
        });
    }

    // ponytail: one worker per feed, no queue, per-JVM quota; share quotas before scaling across instances.
    private final ExecutorService worker = singleWorker("htx-spot");
    private final ExecutorService historyWorker = singleWorker("htx-spot-history");
    private final Map<String, Cached<ObjectNode>> cache = new LinkedHashMap<>(16, 0.75f, true);
    // ponytail: serve the latest HTX window only; use a venue history store for deeper paging.
    private final Map<String, Cached<ArrayNode>> historyCache = new LinkedHashMap<>(16, 0.75f, true);
    private long lastHistoryRefresh = System.nanoTime() - HISTORY_REFRESH_INTERVAL_NS;
    private boolean historyRefreshing;
    // ponytail: a single bounded worker and short cache; use a venue history store if the catalogue outgrows it.
    private final ExecutorService trendWorker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(64), task -> {
                Thread thread = new Thread(task, "htx-market-trend");
                thread.setDaemon(true);
                return thread;
            });
    private final Map<String, Trend> trends = new LinkedHashMap<>(16, 0.75f, true);
    private long lastRefresh = System.nanoTime() - REFRESH_INTERVAL_NS;
    private boolean refreshing;

    public HtxSpotService(ExchangeCoinService coins) {
        this.coins = coins;
    }

    private HttpStatus listingStatus(String symbol) {
        if (symbol == null || !SYMBOL.matcher(symbol).matches()) {
            return HttpStatus.BAD_REQUEST;
        }
        try {
            ExchangeCoin coin = coins.findBySymbol(symbol.toUpperCase(Locale.ROOT));
            return coin != null && coin.getEnable() == 1 && coin.getVisible() == 1 ? HttpStatus.OK : HttpStatus.NOT_FOUND;
        } catch (DataAccessException e) {
            log.debug("HTX spot listing check failed ({})", e.getClass().getSimpleName());
            return HttpStatus.SERVICE_UNAVAILABLE;
        }
    }

    public ResponseEntity<ObjectNode> snapshot(String symbol) {
        if (!enabled) return response(HttpStatus.SERVICE_UNAVAILABLE).build();
        HttpStatus listing = listingStatus(symbol);
        if (listing != HttpStatus.OK) return response(listing).build();
        String localSymbol = symbol.toUpperCase(Locale.ROOT);

        synchronized (cache) {
            long now = System.nanoTime();
            Cached<ObjectNode> saved = cache.get(localSymbol);
            if (saved != null && now - saved.fetchedAt < CACHE_TTL_NS
                    && freshBook(saved.body.path("bookTime").longValue(), System.currentTimeMillis())) {
                return response(HttpStatus.OK).body(saved.body.deepCopy());
            }
            if (refreshing || now - lastRefresh < REFRESH_INTERVAL_NS) {
                return response(HttpStatus.SERVICE_UNAVAILABLE).build();
            }
            refreshing = true;
            lastRefresh = now;
        }

        try {
            ObjectNode body = refresh(localSymbol.replace("/", "").toLowerCase(Locale.ROOT));
            synchronized (cache) {
                cache.put(localSymbol, new Cached<>(body.deepCopy()));
                if (cache.size() > CACHE_LIMIT) {
                    cache.remove(cache.keySet().iterator().next());
                }
            }
            return response(HttpStatus.OK).body(body);
        } catch (TimeoutException e) {
            return response(HttpStatus.GATEWAY_TIMEOUT).build();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return response(HttpStatus.SERVICE_UNAVAILABLE).build();
        } catch (RejectedExecutionException e) {
            return response(HttpStatus.SERVICE_UNAVAILABLE).build();
        } catch (ExecutionException e) {
            return upstreamFailure(e);
        } finally {
            synchronized (cache) {
                refreshing = false;
            }
        }
    }

    public ResponseEntity<ObjectNode> history(String symbol, long from, long to, String resolution) {
        if (!enabled) return response(HttpStatus.SERVICE_UNAVAILABLE).build();
        // Inclusive millisecond bounds on HTX candle opens. REST takes size, not arbitrary timestamp bounds.
        long now = System.currentTimeMillis();
        HistoryPeriod period = HistoryPeriod.fromResolution(resolution);
        if (period == null || from < MIN_EPOCH_MS || to < from || to > now + FUTURE_SKEW_MS
                || to - from > HISTORY_LIMIT * period.maxStepMs) {
            return response(HttpStatus.BAD_REQUEST).build();
        }
        HttpStatus listing = listingStatus(symbol);
        if (listing != HttpStatus.OK) return response(listing).build();
        String key = symbol.toUpperCase(Locale.ROOT) + ":" + period.venue;
        ArrayNode bars;
        try {
            bars = latestBars(symbol.replace("/", "").toLowerCase(Locale.ROOT), period, key);
        } catch (TimeoutException e) {
            return response(HttpStatus.GATEWAY_TIMEOUT).build();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return response(HttpStatus.SERVICE_UNAVAILABLE).build();
        } catch (RejectedExecutionException e) {
            return response(HttpStatus.SERVICE_UNAVAILABLE).build();
        } catch (ExecutionException e) {
            return upstreamFailure(e);
        }
        return bars == null ? response(HttpStatus.SERVICE_UNAVAILABLE).build()
                : response(HttpStatus.OK).body(historyWindow(bars, from, to));
    }

    private ArrayNode latestBars(String pair, HistoryPeriod period, String key)
            throws ExecutionException, InterruptedException, TimeoutException {
        synchronized (historyCache) {
            long now = System.nanoTime();
            Cached<ArrayNode> saved = historyCache.get(key);
            if (saved != null && now - saved.fetchedAt < HISTORY_TTL_NS) return saved.body;
            if (historyRefreshing || now - lastHistoryRefresh < HISTORY_REFRESH_INTERVAL_NS) return null;
            historyRefreshing = true;
            lastHistoryRefresh = now;
        }
        try {
            HttpGet request = new HttpGet(klineUrl(pair, period.venue, HISTORY_FETCH_LIMIT));
            ArrayNode bars = await(historyWorker, () -> {
                JsonNode body = validatePayload(read(request, historyClient, MAX_BODY_BYTES), klineChannel(pair, period.venue));
                return historyBars(body.path("data"), period);
            }, 2, request);
            synchronized (historyCache) {
                historyCache.put(key, new Cached<>(bars));
                if (historyCache.size() > HISTORY_CACHE_LIMIT) historyCache.remove(historyCache.keySet().iterator().next());
            }
            return bars;
        } finally {
            synchronized (historyCache) {
                historyRefreshing = false;
            }
        }
    }

    private static ObjectNode historyWindow(ArrayNode bars, long from, long to) {
        int end = bars.size();
        while (end > 0 && bars.get(end - 1).get(0).longValue() > to) end--;
        ObjectNode result = JSON.createObjectNode().put("source", "htx-spot");
        ArrayNode window = result.putArray("bars");
        for (int i = Math.max(0, end - HISTORY_LIMIT); i < end; i++) {
            JsonNode bar = bars.get(i);
            if (bar.get(0).longValue() >= from) window.add(bar.deepCopy());
        }
        return result;
    }

    private static ArrayNode historyBars(JsonNode data, HistoryPeriod period) throws IOException {
        if (array(data).size() > HISTORY_FETCH_LIMIT) throw new IOException("Oversized HTX history");
        long now = System.currentTimeMillis();
        Map<Long, ArrayNode> ordered = new TreeMap<>();
        for (JsonNode row : data) {
            JsonNode id = row.path("id");
            long seconds = id.longValue();
            if (!id.isIntegralNumber() || !id.canConvertToLong() || seconds < MIN_EPOCH_MS / 1000
                    || seconds > (now + FUTURE_SKEW_MS) / 1000 || seconds % period.alignmentSeconds != 0) {
                throw new IOException("Invalid HTX candle open time");
            }
            long time = seconds * 1000;
            BigDecimal open = candleDecimal(row.path("open")), high = candleDecimal(row.path("high"));
            BigDecimal low = candleDecimal(row.path("low")), close = candleDecimal(row.path("close"));
            BigDecimal volume = candleDecimal(row.path("amount")); // Base volume, not quote turnover (`vol`).
            if (low.signum() <= 0 || volume.signum() < 0 || open.compareTo(low) < 0 || close.compareTo(low) < 0
                    || open.compareTo(high) > 0 || close.compareTo(high) > 0) {
                throw new IOException("Invalid HTX candle values");
            }
            ArrayNode bar = JSON.createArrayNode().add(time).add(open).add(high).add(low).add(close).add(volume);
            if (ordered.put(time, bar) != null) throw new IOException("Duplicate HTX candle open time");
        }
        return JSON.createArrayNode().addAll(ordered.values());
    }

    private static BigDecimal candleDecimal(JsonNode node) throws IOException {
        if (!node.isNumber() || !Double.isFinite(node.doubleValue()) || Math.abs((long) node.decimalValue().scale()) > 32) {
            throw new IOException("Invalid HTX candle number");
        }
        return node.decimalValue();
    }

    private ObjectNode refresh(String pair) throws ExecutionException, InterruptedException, TimeoutException {
        HttpGet depth = new HttpGet(ORIGIN + "/market/depth?symbol=" + pair + "&type=step0&depth=" + LIMIT);
        HttpGet trades = new HttpGet(ORIGIN + "/market/history/trade?symbol=" + pair + "&size=" + LIMIT);
        return await(worker, () -> normalize(pair, depth, trades), 4, depth, trades);
    }

    private static <T> T await(ExecutorService executor, Callable<T> job, int seconds, HttpGet... requests)
            throws ExecutionException, InterruptedException, TimeoutException {
        Future<T> task = executor.submit(job);
        try {
            return task.get(seconds, TimeUnit.SECONDS);
        } finally {
            if (!task.isDone()) {
                task.cancel(true);
                for (HttpGet request : requests) request.abort();
            }
        }
    }

    private ObjectNode normalize(String pair, HttpGet depth, HttpGet history) throws IOException {
        JsonNode tick = payload(depth, "market." + pair + ".depth.step0").path("tick");
        long bookTime = sourceTime(tick.path("ts"), System.currentTimeMillis());
        if (!freshBook(bookTime, System.currentTimeMillis())) {
            throw new IOException("Stale HTX book");
        }
        ArrayNode bids = levels(tick.path("bids"), true);
        ArrayNode asks = levels(tick.path("asks"), false);
        if (bids.size() > 0 && asks.size() > 0
                && bids.get(0).get("price").decimalValue().compareTo(asks.get(0).get("price").decimalValue()) >= 0) {
            throw new IOException("Crossed HTX book");
        }

        JsonNode batches = payload(history, "market." + pair + ".trade.detail").path("data");
        long now = System.currentTimeMillis();
        if (!freshBook(bookTime, now)) {
            throw new IOException("Stale HTX book");
        }
        List<ObjectNode> trades = new ArrayList<>();
        for (JsonNode batch : array(batches)) {
            for (JsonNode item : array(batch.path("data"))) {
                String direction = item.path("direction").textValue();
                if (!"buy".equals(direction) && !"sell".equals(direction)) {
                    throw new IOException("Invalid HTX trade direction");
                }
                trades.add(row(item.path("price"), item.path("amount"))
                        .put("time", sourceTime(item.path("ts"), now))
                        .put("direction", "buy".equals(direction) ? "BUY" : "SELL"));
            }
        }
        trades.sort(Comparator.comparingLong((ObjectNode trade) -> trade.get("time").longValue()).reversed());

        ObjectNode result = JSON.createObjectNode().put("source", "htx-spot").put("bookTime", bookTime);
        ObjectNode book = result.putObject("book");
        book.putObject("bid").set("items", bids);
        book.putObject("ask").set("items", asks);
        result.set("trades", firstPage(trades));
        return result;
    }

    private JsonNode payload(HttpGet request, String channel) throws IOException {
        return validatePayload(read(request), channel);
    }

    private static JsonNode validatePayload(JsonNode body, String channel) throws IOException {
        if (body == null || !"ok".equals(body.path("status").textValue())
                || (body.has("ch") && !channel.equals(body.path("ch").textValue()))) {
            throw new IOException("Invalid HTX response envelope");
        }
        return body;
    }

    public JsonNode indicativeTickers() {
        if (!enabled) return JSON.createArrayNode();
        long now = System.currentTimeMillis();
        if (now - lastTickerAttempt >= 15_000) {
            synchronized (this) {
                if (now - lastTickerAttempt >= 15_000) {
                    lastTickerAttempt = now;
                    try {
                        JsonNode next = read(new HttpGet(TICKERS_URL), MAX_TICKER_BYTES);
                        if ("ok".equals(next.path("status").asText()) && next.path("data").isArray()) marketTickers = next;
                    } catch (IOException e) {
                        log.debug("HTX ticker reference unavailable ({})", e.getClass().getSimpleName());
                    }
                }
            }
        }
        JsonNode snapshot = marketTickers;
        long age = snapshot == null ? Long.MAX_VALUE : now - snapshot.path("ts").asLong();
        return age >= -FUTURE_SKEW_MS && age <= MAX_BOOK_AGE_MS ? snapshot.path("data") : JSON.createArrayNode();
    }

    public List<BigDecimal> indicativeTrend(String pair) {
        if (!enabled || !pair.matches("[a-z0-9]{1,20}usdt")) return java.util.Collections.emptyList();
        long now = System.currentTimeMillis();
        synchronized (trends) {
            Trend cached = trends.get(pair);
            if (cached == null) {
                if (trends.size() >= 128) trends.remove(trends.keySet().iterator().next());
                cached = new Trend();
                trends.put(pair, cached);
            }
            if (now >= cached.retryAt && !cached.loading) {
                Trend job = cached;
                job.retryAt = now + 60_000;
                job.loading = true;
                try {
                    trendWorker.execute(() -> loadTrend(pair, job));
                } catch (RejectedExecutionException ignored) {
                    job.loading = false;
                    job.retryAt = now + 15_000;
                }
            }
            return now - cached.loadedAt < 600_000 ? cached.points : java.util.Collections.emptyList();
        }
    }

    private static String klineUrl(String pair, String period, int size) {
        return ORIGIN + "/market/history/kline?symbol=" + pair + "&period=" + period + "&size=" + size;
    }

    private static String klineChannel(String pair, String period) {
        return "market." + pair + ".kline." + period;
    }

    private void loadTrend(String pair, Trend job) {
        try {
            JsonNode data = payload(new HttpGet(klineUrl(pair, "60min", 24)), klineChannel(pair, "60min")).path("data");
            long now = System.currentTimeMillis();
            List<BigDecimal> points = hourlyCloses(data, now / 1000);
            if (!points.isEmpty()) synchronized (trends) {
                job.points = points;
                job.loadedAt = now;
                job.retryAt = now + 300_000;
            }
        } catch (IOException e) {
            log.debug("HTX trend unavailable ({})", e.getClass().getSimpleName());
        } finally {
            synchronized (trends) { job.loading = false; }
        }
    }

    static List<BigDecimal> hourlyCloses(JsonNode data, long now) throws IOException {
        // Reject gaps rather than drawing unequal time intervals at equal spacing.
        long hour = now / 3600 * 3600;
        Map<Long, BigDecimal> byTime = new java.util.TreeMap<>();
        for (JsonNode row : array(data)) {
            JsonNode id = row.path("id");
            if (!id.isIntegralNumber() || !id.canConvertToLong()) continue;
            long time = id.longValue();
            if (time > hour || time <= hour - 24 * 3600 || time % 3600 != 0) continue;
            if (byTime.put(time, positiveDecimal(row.path("close"))) != null) return java.util.Collections.emptyList();
        }
        if (byTime.size() != 24) return java.util.Collections.emptyList();
        return java.util.Collections.unmodifiableList(new ArrayList<>(byTime.values()));
    }

    JsonNode read(HttpGet request) throws IOException {
        return read(request, MAX_BODY_BYTES);
    }

    private JsonNode read(HttpGet request, int maxBytes) throws IOException {
        return read(request, client, maxBytes);
    }

    JsonNode read(HttpGet request, CloseableHttpClient client, int maxBytes) throws IOException {
        request.setHeader("Accept", "application/json");
        try (CloseableHttpResponse response = client.execute(request)) {
            HttpEntity entity = response.getEntity();
            if (response.getStatusLine().getStatusCode() != 200 || entity == null
                    || entity.getContentLength() > maxBytes) {
                throw new IOException("HTX response unavailable");
            }
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            InputStream input = entity.getContent(); // Closed by the response, without draining on rejection.
            byte[] chunk = new byte[4096];
            for (int n; (n = input.read(chunk)) != -1;) {
                if (body.size() + n > maxBytes) {
                    throw new IOException("HTX response too large");
                }
                body.write(chunk, 0, n);
            }
            byte[] bytes = body.toByteArray();
            try (JsonParser parser = JSON.getFactory().createParser(bytes)) {
                int nesting = 0;
                for (JsonToken token; (token = parser.nextToken()) != null;) {
                    if (token.isStructStart() && ++nesting > 16) {
                        throw new IOException("HTX JSON nesting limit exceeded");
                    }
                    if (token.isStructEnd()) {
                        nesting--;
                    }
                    if (token.isNumeric() && parser.getTextLength() > 128) {
                        throw new IOException("HTX JSON number limit exceeded");
                    }
                }
            }
            return JSON.readTree(bytes);
        }
    }

    private static ArrayNode levels(JsonNode items, boolean bids) throws IOException {
        List<ObjectNode> rows = new ArrayList<>();
        for (JsonNode item : array(items)) {
            if (!item.isArray() || item.size() != 2) {
                throw new IOException("Invalid HTX level");
            }
            rows.add(row(item.get(0), item.get(1)));
        }
        Comparator<ObjectNode> byPrice = Comparator.comparing(row -> row.get("price").decimalValue());
        rows.sort(bids ? byPrice.reversed() : byPrice);
        return firstPage(rows);
    }

    private static ArrayNode firstPage(List<ObjectNode> rows) {
        return JSON.createArrayNode().addAll(rows.subList(0, Math.min(rows.size(), LIMIT)));
    }

    private static JsonNode array(JsonNode node) throws IOException {
        if (!node.isArray()) {
            throw new IOException("Missing HTX array");
        }
        return node;
    }

    private static ObjectNode row(JsonNode price, JsonNode amount) throws IOException {
        return JSON.createObjectNode().put("price", positiveDecimal(price)).put("amount", positiveDecimal(amount));
    }

    private static BigDecimal positiveDecimal(JsonNode number) throws IOException {
        double value = number.doubleValue();
        if (!number.isNumber() || !Double.isFinite(value) || value <= 0) {
            throw new IOException("Invalid HTX price or amount");
        }
        return number.decimalValue();
    }

    private static long sourceTime(JsonNode node, long now) throws IOException {
        long time = node.longValue();
        if (!node.isIntegralNumber() || !node.canConvertToLong() || time < MIN_EPOCH_MS || time > now + FUTURE_SKEW_MS) {
            throw new IOException("Invalid HTX epoch milliseconds");
        }
        return time;
    }

    private static boolean freshBook(long time, long now) {
        return time >= now - MAX_BOOK_AGE_MS && time <= now + FUTURE_SKEW_MS;
    }

    private static ResponseEntity.BodyBuilder response(HttpStatus status) {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore());
    }

    private static ResponseEntity<ObjectNode> upstreamFailure(ExecutionException e) {
        Throwable cause = e.getCause();
        log.debug("HTX spot refresh failed ({})", cause.getClass().getSimpleName());
        return response(cause instanceof SocketTimeoutException || cause instanceof ConnectTimeoutException
                ? HttpStatus.GATEWAY_TIMEOUT : HttpStatus.BAD_GATEWAY).build();
    }

    @Override
    @PreDestroy
    public void close() throws IOException {
        worker.shutdownNow();
        trendWorker.shutdownNow();
        historyWorker.shutdownNow();
        try {
            client.close();
        } finally {
            historyClient.close();
        }
    }

    private enum HistoryPeriod {
        M1("1min", 1, 1), M5("5min", 5, 5), M15("15min", 15, 15), M30("30min", 30, 30),
        H1("60min", 60, 60), H4("4hour", 240, 240),
        D1("1day", 1_440, 60), W1("1week", 10_080, 60), MONTH("1mon", 44_640, 60);

        final String venue;
        final long maxStepMs;
        final long alignmentSeconds;

        HistoryPeriod(String venue, int maxMinutes, int alignmentMinutes) {
            this.venue = venue;
            this.maxStepMs = TimeUnit.MINUTES.toMillis(maxMinutes);
            // Calendar bars are hour-aligned at the venue's offset, not UTC intervals or 30-day buckets.
            this.alignmentSeconds = TimeUnit.MINUTES.toSeconds(alignmentMinutes);
        }

        static HistoryPeriod fromResolution(String resolution) {
            if (resolution == null) return null;
            switch (resolution) {
                case "1": return M1;
                case "5": return M5;
                case "15": return M15;
                case "30": return M30;
                case "60": return H1;
                case "240": return H4;
                case "1D": return D1;
                case "1W": return W1;
                case "1M": return MONTH;
                default: return null;
            }
        }
    }

    private static final class Trend {
        long retryAt;
        long loadedAt;
        boolean loading;
        List<BigDecimal> points = java.util.Collections.emptyList();
    }

    private static final class Cached<T> {
        final long fetchedAt = System.nanoTime();
        final T body;

        Cached(T body) {
            this.body = body;
        }
    }
}
