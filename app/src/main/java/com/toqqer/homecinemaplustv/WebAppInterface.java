package com.toqqer.homecinemaplustv;

import android.content.Context;
import android.net.Uri;
import android.util.Log;
import android.webkit.JavascriptInterface;
import android.widget.Toast;

import androidx.media3.common.C;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.common.util.Util;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public class WebAppInterface {
    private Context context;
    private MainActivity activity;

    public WebAppInterface(Context context) {
        this.context = context;
        if (context instanceof MainActivity) {
            this.activity = (MainActivity) context;
        }
    }

    @UnstableApi
    @JavascriptInterface
    public void openVideoPlayer(final String jsonData) {
        Log.d("WebAppInterface", "Received video data: " + jsonData);
        try {
            final JsonObject json = JsonParser.parseString(jsonData).getAsJsonObject();
            final String videoUrl = json.get("videoUrl").getAsString();
            final String drmLicenseUrl = json.has("drmLicenseUrl") && !json.get("drmLicenseUrl").isJsonNull()
                    ? json.get("drmLicenseUrl").getAsString() : "";
            final String authToken = json.has("authToken") && !json.get("authToken").isJsonNull()
                    ? json.get("authToken").getAsString() : "";
            // Stream type: honour the web-provided value when present; otherwise infer from the
            // URL. Backend serves DASH as *.mpd (Widevine) and HLS as *.m3u8 (no DRM). Defaulting
            // blindly to "dash" made HLS titles crash the DashManifestParser on the #EXTM3U playlist.
            final String streamType;
            if (json.has("streamType") && !json.get("streamType").isJsonNull()
                    && !json.get("streamType").getAsString().isEmpty()) {
                streamType = json.get("streamType").getAsString();
            } else {
                int inferred = Util.inferContentType(Uri.parse(videoUrl));
                streamType = (inferred == C.CONTENT_TYPE_HLS) ? "hls" : "dash";
                Log.d("WebAppInterface", "streamType not supplied by web; inferred '" + streamType
                        + "' from URL (contentType=" + inferred + ")");
            }

            final JsonObject videoLibrary = json.get("videoLibrary").getAsJsonObject();
            final String videoId = videoLibrary.get("vidLibId").getAsString();

            // Live-stream detection: prefer top-level isLive, fall back to videoLibrary.isLive
            final boolean isLive = readBool(json, "isLive") || readBool(videoLibrary, "isLive");

            Log.d("WebAppInterface", "Extracted videoId: " + videoId);
            Log.d("WebAppInterface", "Stream type: " + streamType + " | isLive: " + isLive);
            Log.d("WebAppInterface", "Video Library: " + videoLibrary.toString());

            if (activity != null) {
                activity.runOnUiThread(new Runnable() {
                    @UnstableApi
                    @Override
                    public void run() {
                        activity.startPlayback(videoUrl, drmLicenseUrl, authToken, videoLibrary, videoId, streamType, isLive);
                    }
                });
            }
        } catch (Exception e) {
            Log.e("WebAppInterface", "Error parsing JSON: " + e.getMessage());
            if(activity != null){
                activity.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        Toast.makeText(activity, "Could not start PLayback", Toast.LENGTH_LONG).show();
                    }
                });
            }
        }
    }

    /** Push live viewer count from web (call via window.AndroidTV.updateLiveViewers(n)). */
    @JavascriptInterface
    public void updateLiveViewers(final int count) {
        if (activity != null) {
            activity.postLiveViewerCount(count);
        }
    }

    private boolean readBool(JsonObject obj, String key) {
        if (obj == null || !obj.has(key)) return false;
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull()) return false;
        try {
            return el.getAsBoolean();
        } catch (Exception e) {
            return false;
        }
    }
}
