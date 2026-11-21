package dev.xcrafttm.xcframe.paper.net;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** What the server knows about one online player's client. Main thread only. */
public final class Session {

    public enum State {
        /** Joined, waiting for the mod's hello. Nothing is shown yet. */
        PENDING,
        /** The mod answered: HD frames over the plugin channel. */
        MODDED,
        /** No (compatible) mod: map fallback. */
        VANILLA
    }

    private final UUID playerId;
    private State state = State.PENDING;
    private boolean awaitingChannels;
    private String modVersion = "";
    private int maxTextureSize = 2048;
    private String world = "";
    private final Set<UUID> visible = new HashSet<>();
    /** Media hashes queued or being sent, so repeated requests are ignored. */
    final Set<String> mediaInFlight = new HashSet<>();
    final Deque<MediaSender.Transfer> transfers = new ArrayDeque<>();
    double sendBudget;
    private final Deque<Long> uploadTimes = new ArrayDeque<>();

    public Session(UUID playerId) {
        this.playerId = playerId;
    }

    public UUID playerId() {
        return playerId;
    }

    public State state() {
        return state;
    }

    public void state(State newState) {
        this.state = newState;
    }

    public boolean modded() {
        return state == State.MODDED;
    }

    public boolean awaitingChannels() {
        return awaitingChannels;
    }

    public void awaitingChannels(boolean value) {
        this.awaitingChannels = value;
    }

    public String modVersion() {
        return modVersion;
    }

    public int maxTextureSize() {
        return maxTextureSize;
    }

    public void hello(String version, int textureSize) {
        this.modVersion = version;
        this.maxTextureSize = textureSize;
    }

    /** World key the visible set belongs to. */
    public String world() {
        return world;
    }

    public void world(String key) {
        this.world = key;
    }

    /** Frame ids currently shown to this player (HD or fallback). */
    public Set<UUID> visible() {
        return visible;
    }

    /** Sliding one-minute window. Returns false (and records nothing) when the limit is reached. */
    public boolean tryUpload(int perMinute) {
        long now = System.currentTimeMillis();
        while (!uploadTimes.isEmpty() && now - uploadTimes.peekFirst() > 60_000) {
            uploadTimes.pollFirst();
        }
        if (uploadTimes.size() >= perMinute) {
            return false;
        }
        uploadTimes.addLast(now);
        return true;
    }
}
