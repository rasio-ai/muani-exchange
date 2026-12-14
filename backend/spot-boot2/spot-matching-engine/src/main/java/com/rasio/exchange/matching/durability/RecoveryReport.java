package com.rasio.exchange.matching.durability;

import com.alibaba.fastjson.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** What a boot recovery did for one symbol. Exposed by {@code /monitor/durability} and asserted by the chaos drill. */
public final class RecoveryReport {

    public String symbol;
    /** FRESH (no durable state: DB bootstrap), SNAPSHOT (snapshot only), REPLAY (snapshot and/or WAL tail replayed) */
    public String mode = "FRESH";
    public boolean fellBack;
    public String fallbackReason;
    public boolean tornTail;
    public long snapshotSeq;
    public long replayedCommands;
    public long lastSeq;
    public long releasedSeq;
    public int restoredOrders;
    public int republishedOutputs;
    public int republishedFills;
    public int skippedSettledFills;
    public int republishedCompleted;
    public int republishedCancels;
    public int closedInDb;
    public int injectedFromDb;
    public int unknownInDb;
    public int adoptedCompleted;
    public final List<String> mismatches = new ArrayList<String>();
    public long tookMs;

    public JSONObject toJson() {
        JSONObject j = new JSONObject(true);
        j.put("symbol", symbol);
        j.put("mode", mode);
        j.put("fellBack", fellBack);
        j.put("fallbackReason", fallbackReason);
        j.put("tornTail", tornTail);
        j.put("snapshotSeq", snapshotSeq);
        j.put("replayedCommands", replayedCommands);
        j.put("lastSeq", lastSeq);
        j.put("releasedSeq", releasedSeq);
        j.put("restoredOrders", restoredOrders);
        j.put("republishedOutputs", republishedOutputs);
        j.put("republishedFills", republishedFills);
        j.put("skippedSettledFills", skippedSettledFills);
        j.put("republishedCompleted", republishedCompleted);
        j.put("republishedCancels", republishedCancels);
        j.put("closedInDb", closedInDb);
        j.put("injectedFromDb", injectedFromDb);
        j.put("unknownInDb", unknownInDb);
        j.put("adoptedCompleted", adoptedCompleted);
        j.put("mismatches", mismatches);
        j.put("tookMs", tookMs);
        return j;
    }
}
