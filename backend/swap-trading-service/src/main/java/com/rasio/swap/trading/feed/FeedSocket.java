package com.rasio.swap.trading.feed;

import com.rasio.swap.trading.engine.ContractCoinMatch;
import com.rasio.swap.trading.engine.ContractCoinMatchFactory;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.drafts.Draft_6455;
import org.java_websocket.handshake.ServerHandshake;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.net.Socket;
import java.net.URI;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * One venue WebSocket connection (tradfi1). Single-use: VenueFeeds.Slot builds a fresh instance for every
 * (re)connect and only ever calls the non-blocking connect()/close(). Logging: open/close/errors at INFO/WARN,
 * nothing per message.
 */
abstract class FeedSocket extends WebSocketClient {
    protected final Logger log = LoggerFactory.getLogger(getClass());
    final String name;
    private final Map<String, String> contractOf = new HashMap<>(); // venue symbol -> contract (XAUUSDT -> XAU/USDT)
    private final ContractCoinMatchFactory factory;
    volatile long lastMessageAt;
    volatile boolean opened;
    private long badMessages;

    FeedSocket(String name, URI uri, Map<String, String> routes, ContractCoinMatchFactory factory) {
        this(name, uri, routes, factory, new Draft_6455());
    }

    FeedSocket(String name, URI uri, Map<String, String> routes, ContractCoinMatchFactory factory, Draft_6455 draft) {
        super(uri, draft, null, 10_000);
        this.name = name;
        this.factory = factory;
        routes.forEach((contract, venue) -> {
            if (contractOf.putIfAbsent(venue.toUpperCase(Locale.ROOT), contract) != null) {
                throw new IllegalArgumentException("Repeated feed instrument: " + venue);
            }
        });
        setConnectionLostTimeout(0); // VenueFeeds' heartbeat + silence watchdog replace the library's ping timer
    }

    /** Parses one text frame and pushes it into the engine. Package-private for the parsing tests. */
    abstract void handle(String message);

    void subscribe() { }

    void heartbeat() { sendPing(); }

    /** Engine of a venue symbol, or null for a symbol this socket does not route. */
    ContractCoinMatch match(String venueSymbol) {
        String contract = venueSymbol == null ? null : contractOf.get(venueSymbol.toUpperCase(Locale.ROOT));
        return contract == null ? null : factory.getContractCoinMatch(contract);
    }

    static boolean positive(BigDecimal v) { return v != null && v.signum() > 0; }

    /** close() plus the raw socket, so a read stuck in a TLS handshake cannot keep its thread alive. */
    void kill() {
        try {
            close();
            Socket s = getSocket();
            if (s != null) s.close();
        } catch (Exception ignored) {
            // best effort: the instance is discarded either way
        }
    }

    @Override
    public void onOpen(ServerHandshake handshake) {
        lastMessageAt = System.currentTimeMillis();
        opened = true;
        log.info("[{}] open {}", name, getURI());
        subscribe();
    }

    @Override
    public final void onMessage(String message) {
        lastMessageAt = System.currentTimeMillis();
        try {
            handle(message);
        } catch (RuntimeException e) {
            if (badMessages++ % 1000 == 0) { // first one, then every 1000th: a format change must not flood the log
                log.warn("[{}] unparsable message #{}: {} ({})", name, badMessages,
                        message.length() > 200 ? message.substring(0, 200) : message, e.toString());
            }
        }
    }

    @Override
    public void onClose(int code, String reason, boolean remote) {
        log.warn("[{}] closed {} {} remote={}", name, code, reason, remote);
    }

    @Override
    public void onError(Exception e) {
        log.warn("[{}] error {}", name, e.toString());
    }
}
