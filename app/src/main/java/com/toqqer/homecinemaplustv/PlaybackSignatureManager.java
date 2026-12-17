package com.toqqer.homecinemaplustv;

import android.util.Log;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Client side of the per-asset media cookie-auth gate (OpenProject #3095 / #3145).
 *
 * <p>Dev serves every file under {@code /toqqer/static/post_videos/} behind an Nginx gate that
 * requires a short-lived signed cookie {@code __Secure-tqr_play_sig_<assetId>}. Without it every
 * manifest/segment/key request returns 403. This manager fetches that cookie by calling
 * {@code POST <origin>/api/playback/sign} with the STB Bearer JWT and refreshes it during playback.
 *
 * <p>The cookie is stored by the JVM-wide {@link java.net.CookieManager} installed in
 * {@code MainActivity.onCreate}. Because both this sign call ({@link HttpURLConnection}) and
 * ExoPlayer's {@code DefaultHttpDataSource} use that same default {@link java.net.CookieHandler},
 * the cookie is automatically attached to subsequent media requests — no per-client plumbing.
 *
 * <p><b>Safety:</b> signing only ever runs for URLs under {@link #MEDIA_PATH_PREFIX}. Prod media
 * (served from a different host/path) never matches, so prod playback is untouched. All failures
 * are best-effort (logged, non-fatal) so this can never hard-break playback.
 */
public final class PlaybackSignatureManager {

    private static final String TAG = "PlaybackSig";

    /** Only URLs under this path are gated; everything else is ignored (prod-safe). */
    static final String MEDIA_PATH_PREFIX = "/toqqer/static/post_videos/";
    // STB controller-relative path (TQR_SERVICE + "playback/sign"); NOT under /api.
    private static final String SIGN_PATH = "/playback/sign";

    private static final long REFRESH_INTERVAL_MS = 180_000L; // 3 min (cookie TTL is 5 min)
    private static final int CONNECT_TIMEOUT_MS = 8_000;
    private static final int READ_TIMEOUT_MS = 8_000;

    private static final Pattern ASSET_ID_REGEX = Pattern.compile("(VID|SER)_\\d+");
    // Live/HLS (#3141): .../post_videos/live/<streamId>/...
    private static final Pattern LIVE_ID_REGEX = Pattern.compile("/post_videos/live/(\\d+)/");
    private static final Pattern IMAGE_EXT_REGEX =
            Pattern.compile("\\.(jpg|jpeg|png|webp|gif|svg)$", Pattern.CASE_INSENSITIVE);

    private static final PlaybackSignatureManager INSTANCE = new PlaybackSignatureManager();

    public static PlaybackSignatureManager get() { return INSTANCE; }

    /** STB Bearer JWT, refreshed from the WebView's localStorage before each playback. */
    private volatile String jwt = "";
    /** Scheme+host the sign endpoint lives on, derived from the media URL origin. */
    private volatile String origin = "";

    private final ConcurrentHashMap<String, Long> assetExpiry = new ConcurrentHashMap<>();
    /** assetId -> "name=value" of the signed cookie, attached explicitly to media requests. */
    private final ConcurrentHashMap<String, String> assetCookie = new ConcurrentHashMap<>();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "PlaybackSigRefresh");
        t.setDaemon(true);
        return t;
    });
    private ScheduledFuture<?> refreshFuture;

    private PlaybackSignatureManager() {}

    /** Called from the UI thread when a playback starts, before the player fetches the manifest. */
    public void configureForPlayback(String videoUrl, String bearerJwt) {
        if (bearerJwt != null && !bearerJwt.isEmpty()) this.jwt = bearerJwt;
        this.origin = deriveOrigin(videoUrl);
    }

    /** Cache the latest STB JWT (read periodically from the WebView while browsing). */
    public void setJwt(String bearerJwt) {
        if (bearerJwt != null && !bearerJwt.isEmpty()) this.jwt = bearerJwt;
    }

    /** True when this URL is a gated media file that needs a signed cookie. */
    static boolean isGatedMediaUrl(String url) {
        return url != null
                && url.contains(MEDIA_PATH_PREFIX)
                && !IMAGE_EXT_REGEX.matcher(url).find();
    }

    /** VID_/SER_ VOD id, or numeric live streamId. Null when nothing recognizable. */
    static String extractAssetId(String url) {
        if (url == null) return null;
        Matcher live = LIVE_ID_REGEX.matcher(url);
        if (live.find()) return live.group(1);
        Matcher vod = ASSET_ID_REGEX.matcher(url);
        return vod.find() ? vod.group() : null;
    }

    /**
     * Blocking. Ensures a fresh signed cookie exists for the asset backing {@code url}.
     * Safe to call from ExoPlayer loader threads. Never throws — failures are logged.
     */
    public void ensureSignedBlocking(String url) {
        if (!isGatedMediaUrl(url)) { Log.d(TAG, "ensureSigned: not gated " + url); return; }
        String assetId = extractAssetId(url);
        if (assetId == null) {
            Log.w(TAG, "Gated URL with no recognizable assetId: " + url);
            return;
        }
        Long exp = assetExpiry.get(assetId);
        if (exp != null && exp > System.currentTimeMillis() + 5_000L) {
            Log.d(TAG, "ensureSigned: fresh " + assetId);
            return; // still fresh
        }
        Log.d(TAG, "ensureSigned: signing " + assetId);
        signBlocking(assetId);
        scheduleRefresh(assetId);
    }

    private void signBlocking(String assetId) {
        String originSnapshot = this.origin;
        if (originSnapshot.isEmpty()) {
            Log.w(TAG, "No origin configured; cannot sign " + assetId);
            return;
        }
        // The JWT is read asynchronously from the WebView at playback start; give it a moment.
        String jwtSnapshot = awaitJwt(1_500L);
        if (jwtSnapshot.isEmpty()) {
            Log.w(TAG, "No JWT available; cannot sign " + assetId);
            return;
        }
        boolean isLive = assetId.matches("\\d+"); // numeric => live streamId (#3141)
        String body = isLive
                ? "{\"streamId\":" + assetId + "}"
                : "{\"assetId\":\"" + assetId + "\"}";

        HttpURLConnection conn = null;
        try {
            URL signUrl = new URL(originSnapshot + SIGN_PATH);
            conn = (HttpURLConnection) signUrl.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Authorization", "Bearer " + jwtSnapshot);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }
            int code = conn.getResponseCode();
            if (code == 200) {
                captureCookie(conn, assetId);
                long expiresAt = readExpiresAt(conn);
                assetExpiry.put(assetId, expiresAt);
                Log.d(TAG, "Signed " + assetId + " (expiresAt=" + expiresAt
                        + ", cookie=" + (assetCookie.containsKey(assetId) ? "yes" : "MISSING") + ")");
            } else {
                Log.w(TAG, "Sign " + assetId + " failed: HTTP " + code);
            }
        } catch (Exception e) {
            Log.w(TAG, "Sign " + assetId + " error: " + e.getMessage());
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** The signed cookie header ("name=value") for the asset backing {@code url}, or null. */
    public String cookieHeaderFor(String url) {
        String assetId = extractAssetId(url);
        return assetId == null ? null : assetCookie.get(assetId);
    }

    /** Pull the __Secure-tqr_play_sig_* cookie out of the sign response and remember it. */
    private void captureCookie(HttpURLConnection conn, String assetId) {
        for (Map.Entry<String, java.util.List<String>> e : conn.getHeaderFields().entrySet()) {
            if (e.getKey() == null || !e.getKey().equalsIgnoreCase("Set-Cookie")) continue;
            for (String sc : e.getValue()) {
                if (sc != null && sc.startsWith("__Secure-tqr_play_sig_")) {
                    assetCookie.put(assetId, sc.split(";", 2)[0].trim());
                    return;
                }
            }
        }
        Log.w(TAG, "Sign response had no __Secure-tqr_play_sig_ cookie for " + assetId);
    }

    private long readExpiresAt(HttpURLConnection conn) {
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) sb.append(line);
            JsonObject json = JsonParser.parseString(sb.toString()).getAsJsonObject();
            JsonObject data = json.has("data") && json.get("data").isJsonObject()
                    ? json.getAsJsonObject("data") : json;
            if (data.has("expiresAt")) return data.get("expiresAt").getAsLong();
        } catch (Exception e) {
            Log.w(TAG, "Could not parse expiresAt: " + e.getMessage());
        }
        // Fall back to a conservative local TTL so the refresh timer still runs.
        return System.currentTimeMillis() + 240_000L;
    }

    private synchronized void scheduleRefresh(String assetId) {
        if (refreshFuture != null) refreshFuture.cancel(false);
        refreshFuture = scheduler.scheduleWithFixedDelay(
                () -> signBlocking(assetId),
                REFRESH_INTERVAL_MS, REFRESH_INTERVAL_MS, TimeUnit.MILLISECONDS);
    }

    /** Call when playback stops (BACK / release) to end refreshes. */
    public synchronized void stop() {
        if (refreshFuture != null) {
            refreshFuture.cancel(false);
            refreshFuture = null;
        }
    }

    /** Wait briefly for the async-loaded JWT so the first sign after play doesn't miss it. */
    private String awaitJwt(long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        String j = this.jwt;
        while (j.isEmpty() && System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            j = this.jwt;
        }
        return j;
    }

    private static String deriveOrigin(String url) {
        try {
            URL u = new URL(url);
            String base = u.getProtocol() + "://" + u.getHost();
            if (u.getPort() != -1) base += ":" + u.getPort();
            return base;
        } catch (Exception e) {
            return "";
        }
    }
}
