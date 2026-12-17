    package com.toqqer.homecinemaplustv;

    import android.app.Activity;
    import android.net.Uri;
    import android.os.Build;
    import android.os.Bundle;
    import android.os.Handler;
    import android.os.Looper;
    import android.util.Base64;
    import android.util.Log;
    import android.util.Pair;
    import android.view.Gravity;
    import android.view.KeyEvent;
    import android.view.View;
    import android.view.WindowManager;
    import android.view.animation.AlphaAnimation;
    import android.view.animation.Animation;
    import android.view.animation.LinearInterpolator;
    import android.view.animation.DecelerateInterpolator;
    import android.view.animation.ScaleAnimation;
    import android.view.animation.AnimationSet;
    import android.view.animation.AccelerateDecelerateInterpolator;
    import android.webkit.JavascriptInterface;
    import android.webkit.ValueCallback;
    import android.webkit.WebChromeClient;
    import android.webkit.WebSettings;
    import android.webkit.WebView;
    import android.webkit.WebViewClient;
    import android.widget.Button;
    import android.widget.ImageButton;
    import android.widget.ImageView;
    import android.widget.LinearLayout;
    import android.widget.TextView;

    import java.io.BufferedReader;
    import java.io.InputStreamReader;
    import java.net.HttpURLConnection;
    import java.net.URL;
    import java.util.concurrent.ExecutorService;
    import java.util.concurrent.Executors;

    import androidx.annotation.OptIn;
    import androidx.annotation.RequiresApi;
    import androidx.media3.common.DrmInitData;
    import androidx.media3.common.Format;
    import androidx.media3.common.MediaItem;
    import androidx.media3.common.MimeTypes;
    import androidx.media3.common.Player;
    import androidx.media3.common.TrackSelectionParameters;
    import androidx.media3.common.Tracks;
    import androidx.media3.common.util.UnstableApi;
    import androidx.media3.datasource.DefaultHttpDataSource;
    import androidx.media3.datasource.HttpDataSource;
    import java.net.CookieHandler;
    import java.net.CookieManager;
    import java.net.CookiePolicy;
    import androidx.media3.datasource.HttpDataSource;
    import androidx.media3.exoplayer.ExoPlaybackException;
    import androidx.media3.exoplayer.ExoPlayer;
    import androidx.media3.exoplayer.dash.DashMediaSource;
    import androidx.media3.exoplayer.hls.HlsMediaSource;
    import androidx.media3.exoplayer.dash.DashUtil;
    import androidx.media3.exoplayer.dash.manifest.DashManifest;
    import androidx.media3.exoplayer.dash.manifest.Period;
    import androidx.media3.exoplayer.drm.DefaultDrmSessionManager;
    import androidx.media3.exoplayer.drm.DrmSession;
    import androidx.media3.exoplayer.drm.DrmSessionEventListener;
    import androidx.media3.exoplayer.drm.FrameworkMediaDrm;
    import androidx.media3.exoplayer.drm.HttpMediaDrmCallback;
    import androidx.media3.exoplayer.drm.OfflineLicenseHelper;
    import androidx.media3.exoplayer.drm.KeysExpiredException;
    import androidx.media3.exoplayer.source.MediaSource;
    import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;
    import androidx.media3.ui.AspectRatioFrameLayout;
    import androidx.media3.ui.PlayerView;
    import androidx.security.crypto.EncryptedSharedPreferences;
    import androidx.security.crypto.MasterKeys;

    import com.google.common.collect.ImmutableList;
    import com.google.gson.JsonArray;
    import com.google.gson.JsonElement;
    import com.google.gson.JsonObject;
    import com.google.gson.JsonParser;

    import java.lang.reflect.Field;
    import java.util.HashMap;
    import java.util.Map;
    import java.util.UUID;
    import android.widget.PopupWindow;
    import android.widget.Toast;

    public class MainActivity extends Activity {

        private static final String TAG = "MainActivity";
        private static final String DRM_TAG = "DRM_LICENSE";
        private static final String SECURITY_LEVEL_L1 = "L1";
        private static final String SECURITY_LEVEL_L3 = "L3";
        private WebView webView;
        // Cookie-auth (#3095/#3145): periodically caches the STB JWT from the WebView while browsing,
        // so it's ready before playback (the WebView is paused during playback and can't be read then).
        private final android.os.Handler jwtSyncHandler =
                new android.os.Handler(android.os.Looper.getMainLooper());
        // Player UI (#3151): updates the remaining-time label while playing.
        private final android.os.Handler remainingHandler =
                new android.os.Handler(android.os.Looper.getMainLooper());
        private final Runnable remainingUpdater = new Runnable() {
            @Override public void run() {
                updateRemainingTime();
                remainingHandler.postDelayed(this, 500);
            }
        };
        private View splashOverlay;
        private View splashGlow;
        private View splashLogo;
        private PlayerView playerView;
        private ExoPlayer exoPlayer;
        private android.content.SharedPreferences drmPrefs;
        @UnstableApi
        private DefaultTrackSelector trackSelector;
        private static final UUID WIDEVINE_UUID = new UUID(-0x121074568629b532L, -0x5c37D8232ae2de13L);
        private static final String DRM_PREFS_NAME = "drm_prefs";
        private static final String DRM_KEY_SET_ID = "widevine_key_set_id";

        private boolean isRetryingPlayback = false;
        private String currentVideoUrl;
        private String currentLicenseUrl;
        private String currentAuthToken;
        private JsonObject currentVideoLibrary;
        private boolean hasSubtitles = false;
        private float currentVolume = 1.0f;

        private String currentVideoId;
        private String currentStreamType = "dash";
        private long watchedTimeMillis = 0;
        private long lastPlayTimestamp = 0;
        private boolean isActivelyPlaying = false;

        // ===== Live stream state =====
        private boolean currentIsLive = false;
        private View liveOverlayRoot;
        private View liveTopBar;
        private View liveBottomBar;
        private View liveCenterPlayLayer;
        private View liveEndedLayer;
        private ImageButton liveBackBtn;
        private ImageButton livePlayPauseBtn;
        private ImageButton liveVolumeBtn;
        private ImageButton liveCenterPlayBtn;
        private Button liveIndicatorBtn;
        private Button liveEndedBackBtn;
        private TextView liveTitleText;
        private TextView liveTimeText;
        private TextView liveEndedTitle;
        private TextView liveEndedChannel;
        private TextView liveViewersCount;
        private View liveViewersPill;
        private final Handler liveHideHandler = new Handler(Looper.getMainLooper());
        private static final long LIVE_AUTO_HIDE_MS = 3000L;
        private boolean liveControlsVisible = false;
        private Animation liveDotPulse;
        private final Handler liveViewerHandler = new Handler(Looper.getMainLooper());
        private static final long LIVE_VIEWER_POLL_MS = 15_000L;
        private ExecutorService liveViewerExecutor;

        interface DrmInitDataCallback {
            @UnstableApi
            void onSuccess(DrmInitData drmInitData);
            void onError(Exception e);
        }

        /** Entrance (logo fade + scale-in) and idle glow "breathing" pulse. */
        private void startSplashAnimation() {
            if (splashLogo != null) {
                splashLogo.setAlpha(0f);
                splashLogo.setScaleX(0.9f);
                splashLogo.setScaleY(0.9f);
                splashLogo.animate().alpha(1f).scaleX(1f).scaleY(1f)
                        .setDuration(550)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
            }
            if (splashGlow != null) {
                ScaleAnimation scale = new ScaleAnimation(
                        0.9f, 1.12f, 0.9f, 1.12f,
                        Animation.RELATIVE_TO_SELF, 0.5f,
                        Animation.RELATIVE_TO_SELF, 0.5f);
                scale.setDuration(1800);
                scale.setRepeatCount(Animation.INFINITE);
                scale.setRepeatMode(Animation.REVERSE);
                AlphaAnimation alpha = new AlphaAnimation(0.45f, 0.95f);
                alpha.setDuration(1800);
                alpha.setRepeatCount(Animation.INFINITE);
                alpha.setRepeatMode(Animation.REVERSE);
                AnimationSet set = new AnimationSet(false);
                set.setInterpolator(new AccelerateDecelerateInterpolator());
                set.addAnimation(scale);
                set.addAnimation(alpha);
                splashGlow.startAnimation(set);
            }
        }

        /** Fade out the native splash overlay once the web content is visible. */
        private void hideSplash() {
            if (splashOverlay != null && splashOverlay.getVisibility() != View.GONE) {
                if (splashGlow != null) splashGlow.clearAnimation();
                splashOverlay.animate().alpha(0f).setDuration(300)
                        .withEndAction(() -> splashOverlay.setVisibility(View.GONE)).start();
            }
        }

        @UnstableApi
        @RequiresApi(api = Build.VERSION_CODES.M)
        @Override
        protected void onCreate(Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            setContentView(R.layout.activity_main);

            Log.d(TAG, "onCreate: Initializing MainActivity");

            // Playback cookie-auth (#3095/#3145): install a JVM-wide cookie jar so the sign call and
            // ExoPlayer's DefaultHttpDataSource share the signed media cookie via CookieHandler.
            // Independent of the WebView's own (android.webkit) cookie store, so no interference.
            if (CookieHandler.getDefault() == null) {
                CookieHandler.setDefault(new CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER));
            }

            // Initialize encrypted shared preferences for secure DRM storage
            try {
                String masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC);
                drmPrefs = EncryptedSharedPreferences.create(
                        DRM_PREFS_NAME,
                        masterKeyAlias,
                        this,
                        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                );
                Log.d(DRM_TAG, "EncryptedSharedPreferences initialized successfully");
            } catch (Exception e) {
                Log.e(TAG, "Failed to initialize EncryptedSharedPreferences", e);
            }

            // Native splash overlay (drawn on top of the WebView until it paints)
            splashOverlay = findViewById(R.id.splash_overlay);
            splashGlow = findViewById(R.id.splash_glow);
            splashLogo = findViewById(R.id.splash_logo);
            startSplashAnimation();

            // Setup WebView
            webView = findViewById(R.id.web_view);
            WebSettings webSettings = webView.getSettings();
            webSettings.setJavaScriptEnabled(true);
            webSettings.setDomStorageEnabled(true);
            webSettings.setDatabaseEnabled(true);
            webSettings.setCacheMode(WebSettings.LOAD_DEFAULT);
            webSettings.setAllowContentAccess(true);
            webSettings.setAllowFileAccess(true);
            webSettings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
            webSettings.setUseWideViewPort(true);
            webSettings.setLoadWithOverviewMode(true);
            webSettings.setTextZoom(100);

            webView.setWebViewClient(new WebViewClient() {
                @Override
                public boolean shouldOverrideUrlLoading(WebView view, String url) {
                    view.loadUrl(url);
                    return true;
                }

                // First committed paint of the web page -> the web spinner is now
                // visible, so hand off from the native splash to it.
                @Override
                public void onPageCommitVisible(WebView view, String url) {
                    hideSplash();
                }

                // Backstop in case onPageCommitVisible is missed.
                @Override
                public void onPageFinished(WebView view, String url) {
                    hideSplash();
                }
            });
            webView.setWebChromeClient(new WebChromeClient());
            webView.addJavascriptInterface(new WebAppInterface(this), "AndroidTV");
            webView.addJavascriptInterface(new NativeBridge(), "NativeBridge");
            WebView.setWebContentsDebuggingEnabled(true);
//              webView.loadUrl("https://dev.toqqer.com/toqqer/static/toqqer-ui/@Gundu99/f");
//             webView.loadUrl("https://dev.toqqer.com/toqqer/static/toqqer-ui/");

            // Cookie-auth (#3095/#3145): start caching the STB JWT from the WebView.
            startJwtSync();
         webView.loadUrl("https://homecinemaplus.tv/");
//            webView.loadUrl("https://toqqer.com/ui/@LimpopoTv/f");
//            webView.loadUrl("https://live.flixlocal.com/ui/");

            // Setup Live overlay (initially hidden; shown only when isLive=true)
            setupLiveOverlay();

            // Setup ExoPlayer
            playerView = findViewById(R.id.player_view);
            trackSelector = new DefaultTrackSelector(this);
            exoPlayer = new ExoPlayer.Builder(this)
                    .setTrackSelector(trackSelector)
                    .setSeekBackIncrementMs(10_000)     // #3151: 10s skip buttons
                    .setSeekForwardIncrementMs(10_000)
                    .build();
            playerView.setPlayer(exoPlayer);

            // Setup player event listener - FIXED for Media3 1.4.1
            exoPlayer.addListener(new Player.Listener() {
                @Override
                public void onPlaybackStateChanged(int playbackState) {
                    Log.d(TAG, "Playback state: " + getPlaybackStateName(playbackState));
                    if (playbackState == Player.STATE_READY) {
                        if (!currentIsLive) {
                            playerView.showController();
                        }
                        updateSubtitleMenu();

                        // CHANGE: Start/resume time accumulation if playing
                        if (exoPlayer.isPlaying()) {
                            startAccumulatingWatchTime();
                        }
                    } else if (playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_ENDED) {
                        // CHANGE: Pause accumulation on buffering or end
                        stopAccumulatingWatchTime();
                    }
                    if (playbackState == Player.STATE_ENDED && currentIsLive) {
                        showLiveEndedState();
                    }
                }

                @Override
                public void onPlayWhenReadyChanged(boolean playWhenReady, int reason) {
                    // CHANGE: Handle play/pause changes
                    if (playWhenReady && exoPlayer.getPlaybackState() == Player.STATE_READY) {
                        startAccumulatingWatchTime();
                    } else {
                        stopAccumulatingWatchTime();
                    }
                }

                @Override
                public void onIsPlayingChanged(boolean isPlaying) {
                    // Keep screen on only while actively streaming — lets TCL/Android
                    // screensaver resume normal behavior when paused/stopped/idle.
                    if (isPlaying) {
                        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    } else {
                        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    }
                    if (currentIsLive) {
                        updateLivePlayPauseIcon(isPlaying);
                        if (isPlaying) {
                            if (liveCenterPlayLayer != null) liveCenterPlayLayer.setVisibility(View.GONE);
                            scheduleLiveControlsAutoHide();
                        } else {
                            if (liveCenterPlayLayer != null) liveCenterPlayLayer.setVisibility(View.VISIBLE);
                            cancelLiveControlsAutoHide();
                            showLiveControls();
                        }
                    }
                }

                @UnstableApi @Override
                public void onPlayerError(androidx.media3.common.PlaybackException error) {
                    logPlaybackError(error);
                    if (isDrmExpirationError(error) && !isRetryingPlayback) {
                        Log.w(DRM_TAG, "DRM expired - recovering");
                        clearCachedKeySetId();
                        isRetryingPlayback = true;
                        // CHANGE: Updated call with videoId + isLive
                        startPlayback(currentVideoUrl, currentLicenseUrl, currentAuthToken, currentVideoLibrary, currentVideoId, currentStreamType, currentIsLive);
                    } else {
                        stopPlayback();
                    }
                }

                @Override
                public void onTracksChanged(Tracks tracks) {
                    hasSubtitles = false;
                    for (Tracks.Group group : tracks.getGroups()) {
                        if (group.getType() == androidx.media3.common.C.TRACK_TYPE_TEXT) {
                            hasSubtitles = true;
                            break;
                        }
                    }
                    updateSubtitleMenu();
                }
            });

            // Add dynamic timeout adjustment for settings submenu and reposition popup above
            androidx.media3.ui.PlayerControlView controller = playerView.findViewById(androidx.media3.ui.R.id.exo_controller);
            if (controller != null) {
                // Player UI (#3151): dim unfocused controls / highlight the focused one. Driven in
                // code (not view alpha via XML) because media3 resets button alpha on its updates.
                setupPlayerControlFocus(controller);
                playerView.setControllerVisibilityListener(
                        (androidx.media3.ui.PlayerView.ControllerVisibilityListener) visibility -> {
                            if (visibility == View.VISIBLE) playerView.postDelayed(() -> {
                                reapplyControlDim();
                                wireOptionButtons();
                            }, 30);
                        });
                // Top-right option buttons (#3151): Quality + Audio & Subtitles (Hotstar-style).
                wireOptionButtons();
                android.widget.ImageButton settingsButton = controller.findViewById(androidx.media3.ui.R.id.exo_settings);
                if (settingsButton != null) {
                    try {
                        // Use reflection to get existing OnClickListener
                        Field listenerInfoField = View.class.getDeclaredField("mListenerInfo");
                        listenerInfoField.setAccessible(true);
                        Object listenerInfo = listenerInfoField.get(settingsButton);
                        View.OnClickListener originalClickListener = null;
                        if (listenerInfo != null) {
                            Field onClickField = listenerInfo.getClass().getDeclaredField("mOnClickListener");
                            onClickField.setAccessible(true);
                            originalClickListener = (View.OnClickListener) onClickField.get(listenerInfo);
                        }

                        final View.OnClickListener finalOriginalClick = originalClickListener;
                        settingsButton.setOnClickListener(v -> {
                            try {
                                Field field = androidx.media3.ui.PlayerControlView.class.getDeclaredField("settingsWindow");
                                field.setAccessible(true);
                                PopupWindow popup = (PopupWindow) field.get(controller);
                                if (popup != null) {
                                    popup.setHeight(0);
                                    popup.getContentView().setVisibility(View.INVISIBLE);
                                }
                            } catch (Exception e) {
                                Log.e(TAG, "Error setting popup initial state", e);
                            }

                            if (finalOriginalClick != null) {
                                finalOriginalClick.onClick(v);
                            }

                            try {
                                Field field = androidx.media3.ui.PlayerControlView.class.getDeclaredField("settingsWindow");
                                field.setAccessible(true);
                                PopupWindow popup = (PopupWindow) field.get(controller);
                                if (popup != null) {
                                    // Use reflection to get existing OnDismissListener
                                    Field dismissField = PopupWindow.class.getDeclaredField("mOnDismissListener");
                                    dismissField.setAccessible(true);
                                    PopupWindow.OnDismissListener originalDismiss = (PopupWindow.OnDismissListener) dismissField.get(popup);

                                    final long[] lastDismissTime = {0};
                                    final boolean[] isRepositioning = {false};

                                    popup.setOnDismissListener(() -> {
                                        long currentTime = System.currentTimeMillis();
                                        if (currentTime - lastDismissTime[0] < 200) {
                                            return;
                                        }
                                        lastDismissTime[0] = currentTime;

                                        if (isRepositioning[0]) {
                                            isRepositioning[0] = false;
                                            return;
                                        }
                                        if (originalDismiss != null) {
                                            originalDismiss.onDismiss();
                                        }
                                        controller.setShowTimeoutMs(3000);
                                        controller.postDelayed(() -> {
                                            if (popup.isShowing()) {
                                                controller.setShowTimeoutMs(0);
                                                // Reposition sub popup
                                                popup.getContentView().post(() -> {
                                                    if (popup.isShowing()) {
                                                        isRepositioning[0] = true;
                                                        popup.dismiss();
                                                        popup.getContentView().measure(
                                                                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                                                                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                                                        int popupWidth = popup.getContentView().getMeasuredWidth();
                                                        int popupHeight = popup.getContentView().getMeasuredHeight();
                                                        popup.setWidth(popupWidth);
                                                        popup.setHeight(popupHeight);
                                                        int[] location = new int[2];
                                                        settingsButton.getLocationOnScreen(location);
                                                        int extraPadding = 20; // Adjust this value to move it higher
                                                        int x = location[0] + settingsButton.getWidth() - popupWidth; // Right-aligned
                                                        int y = location[1] - popupHeight - extraPadding; // Above the button with extra padding
                                                        popup.showAtLocation(playerView, Gravity.NO_GRAVITY, x, y);
                                                        popup.getContentView().setVisibility(View.VISIBLE);
                                                    }
                                                });
                                            }
                                        }, 100);
                                    });
                                    controller.setShowTimeoutMs(0);

                                    // Reposition main popup
                                    popup.getContentView().post(() -> {
                                        if (popup.isShowing()) {
                                            isRepositioning[0] = true;
                                            popup.dismiss();
                                            popup.getContentView().measure(
                                                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                                                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                                            int popupWidth = popup.getContentView().getMeasuredWidth();
                                            int popupHeight = popup.getContentView().getMeasuredHeight();
                                            popup.setWidth(popupWidth);
                                            popup.setHeight(popupHeight);
                                            int[] location = new int[2];
                                            settingsButton.getLocationOnScreen(location);
                                            int extraPadding = 20; // Adjust this value to move it higher
                                            int x = location[0] + settingsButton.getWidth() - popupWidth; // Right-aligned
                                            int y = location[1] - popupHeight - extraPadding; // Above the button with extra padding
                                            popup.showAtLocation(playerView, Gravity.NO_GRAVITY, x, y);
                                            popup.getContentView().setVisibility(View.VISIBLE);
                                        }
                                    });
                                }
                            } catch (Exception e) {
                                Log.e(TAG, "Error adjusting controller timeout or position", e);
                            }
                        });
                    } catch (Exception e) {
                        Log.e(TAG, "Error setting up settings button listener", e);
                    }
                    // Player UI (#3151): open our own Settings menu (Quality + Subtitles) instead of
                    // media3's default popup, which has no video-resolution option.
                    settingsButton.setOnClickListener(v -> showPlayerSettingsMenu());
                }
            }

            Log.d(TAG, "onCreate: Complete");
        }


        @UnstableApi
        public void startPlayback(String videoUrl, String licenseUrl, String authToken, JsonObject videoLibrary, String videoId, String streamType, boolean isLive) {
            Log.d(TAG, "Starting Playback - URL: " + videoUrl + " | streamType: " + streamType + " | isLive: " + isLive);
            currentVideoUrl = videoUrl;
            currentLicenseUrl = licenseUrl;
            currentAuthToken = authToken;
            currentVideoLibrary = videoLibrary;
            currentVideoId = videoId;
            currentStreamType = streamType != null ? streamType : "dash";
            currentIsLive = isLive;
            isRetryingPlayback = false;

            // Playback cookie-auth (#3095/#3145): set the media origin now and pull the STB JWT from
            // the web app's localStorage so the signer can fetch the signed media cookie. Best-effort;
            // only affects gated /toqqer/static/post_videos/ URLs (prod media is untouched).
            PlaybackSignatureManager.get().configureForPlayback(videoUrl, null);
            try {
                webView.evaluateJavascript(
                        "(window.localStorage && localStorage.getItem('token')) || ''",
                        value -> PlaybackSignatureManager.get()
                                .configureForPlayback(videoUrl, unquoteJsString(value)));
            } catch (Exception e) {
                Log.w(TAG, "Could not read STB token from WebView: " + e.getMessage());
            }

            // Live vs VOD: web-style overlay for live, native exo controls for VOD
            applyLiveModeUi(isLive, videoLibrary);

            // Reset watch time tracking
            watchedTimeMillis = 0;
            lastPlayTimestamp = 0;
            isActivelyPlaying = false;
            Log.d(TAG, "Watch time tracking reset for videoId: " + currentVideoId);

            try {
                // Pause WebView
                webView.onPause();
                webView.setVisibility(View.INVISIBLE);
                playerView.setVisibility(View.VISIBLE);

                // Player UI (#3151): bind title + metadata onto the new controller overlay (VOD).
                bindPlayerMetadata();
                remainingHandler.removeCallbacks(remainingUpdater);
                remainingHandler.post(remainingUpdater);

                // Parse and set aspect ratio
                parseAndSetAspectRatio();

                boolean isHls = currentStreamType.equals("hls");

                if (isHls) {
                    // HLS: play directly without DRM license acquisition
                    Log.d(TAG, "HLS stream detected, skipping DRM license flow");
                    buildAndPlayMediaSource(videoUrl, licenseUrl, authToken, null);
                } else {
                    // DASH: Widevine DRM flow
                    String securityLevel = getWidevineSecurityLevel();
                    Log.d(DRM_TAG, "Widevine level: " + securityLevel);
                    if (securityLevel.equals(SECURITY_LEVEL_L3)) {
                        Log.w(DRM_TAG, "L3 fallback - limiting to SD");
                        TrackSelectionParameters params = trackSelector.getParameters()
                                .buildUpon()
                                .setMaxVideoSizeSd()
                                .build();
                        trackSelector.setParameters(params);
                    }

                    byte[] keySetId = getCachedKeySetId();
                    if (keySetId != null) {
                        Log.d(DRM_TAG, "Found cached keySetId, validating...");
                        handleCachedLicense(videoUrl, licenseUrl, authToken, keySetId);
                    } else {
                        Log.d(DRM_TAG, "No cached keySetId found, acquiring new license...");
                        acquireNewLicense(videoUrl, licenseUrl, authToken);
                    }
                }

            } catch (Exception e) {
                Log.e(TAG, "Playback start error", e);
                stopPlayback();
                Toast.makeText(this, "Could not start playback", Toast.LENGTH_LONG).show();
            }
        }


        @UnstableApi
        @OptIn(markerClass = UnstableApi.class)
        private String getWidevineSecurityLevel() {
            try {
                FrameworkMediaDrm drm = FrameworkMediaDrm.newInstance(WIDEVINE_UUID);
                String level;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    level = drm.getPropertyString("securityLevel");
                } else {
                    level = SECURITY_LEVEL_L3;  // Safe fallback for older devices
                }
                drm.release();
                return level;
            } catch (Exception e) {
                Log.e(DRM_TAG, "Failed to get security level", e);
                return SECURITY_LEVEL_L3;
            }
        }

        @UnstableApi
        private void parseAndSetAspectRatio() {
            if (currentVideoLibrary == null) {
                Log.d(TAG, "parseAndSetAspectRatio: No videoLibrary data → using default resize mode");
                playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
                return;
            }

            Log.d(TAG, "Parsing aspect ratio from videoLibrary");

            // === NEW FORMAT (current frontend) ===
            // aspectRatio is sent as string e.g. "1920,823,H" or "mediaLayout": ""
            JsonElement aspectElem = currentVideoLibrary.get("aspectRatio");
            if (aspectElem != null && aspectElem.isJsonPrimitive()) {
                String aspectRatio = aspectElem.getAsString().trim();
                if (!aspectRatio.isEmpty()) {
                    if (aspectRatio.contains("H")) {
                        playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FILL);
                        Log.d(TAG, "Set RESIZE_MODE_FILL (H detected in aspectRatio: " + aspectRatio + ")");
                    } else if (aspectRatio.contains("V")) {
                        playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH);
                        Log.d(TAG, "Set RESIZE_MODE_FIXED_WIDTH (V detected in aspectRatio: " + aspectRatio + ")");
                    } else {
                        playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
                        Log.d(TAG, "Set RESIZE_MODE_FIT (no H/V in aspectRatio: " + aspectRatio + ")");
                    }
                    return;
                }
            }

            // Fallback for mediaLayout (sometimes used in JS)
            JsonElement mediaElem = currentVideoLibrary.get("mediaLayout");
            if (mediaElem != null && mediaElem.isJsonPrimitive()) {
                String mediaLayout = mediaElem.getAsString().trim();
                if (!mediaLayout.isEmpty()) {
                    if (mediaLayout.contains("H")) {
                        playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FILL);
                    } else if (mediaLayout.contains("V")) {
                        playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH);
                    } else {
                        playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
                    }
                    Log.d(TAG, "Set resize mode from mediaLayout: " + mediaLayout);
                    return;
                }
            }

            // === OLD FORMAT (properties array) - kept for backward compatibility ===
            JsonArray properties = currentVideoLibrary.getAsJsonArray("properties");
            if (properties != null) {
                for (JsonElement prop : properties) {
                    if (prop.isJsonObject()) {
                        JsonObject obj = prop.getAsJsonObject();
                        JsonElement nameElem = obj.get("name");
                        if (nameElem != null && "scale".equals(nameElem.getAsString())) {
                            JsonElement valueElem = obj.get("value");
                            if (valueElem != null && valueElem.isJsonPrimitive()) {
                                String scale = valueElem.getAsString();
                                if (scale.contains("H")) {
                                    playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FILL);
                                } else if (scale.contains("V")) {
                                    playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH);
                                } else {
                                    playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
                                }
                                Log.d(TAG, "Set resize mode from OLD properties/scale: " + scale);
                                return;
                            }
                        }
                    }
                }
            }

            // Default if nothing found
            playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
            Log.d(TAG, "No aspectRatio or mediaLayout found → default RESIZE_MODE_FIT");
        }

        @UnstableApi
        private void updateSubtitleMenu() {
            if (!hasSubtitles) {
                TrackSelectionParameters params = trackSelector.getParameters()
                        .buildUpon()
                        .setDisabledTextTrackSelectionFlags(androidx.media3.common.C.SELECTION_FLAG_DEFAULT)
                        .build();
                trackSelector.setParameters(params);
            }
        }

        @UnstableApi
        private void handleCachedLicense(String videoUrl, String licenseUrl, String authToken, byte[] keySetId) {
            OfflineLicenseHelper helper = buildOfflineLicenseHelper(licenseUrl, authToken);

            try {
                // Check remaining license duration
                Pair<Long, Long> durations = helper.getLicenseDurationRemainingSec(keySetId);
                long licenseDuration = durations.first;
                long playbackDuration = durations.second;

                Log.d(DRM_TAG, "License duration remaining: " + licenseDuration + " seconds");
                Log.d(DRM_TAG, "Playback duration remaining: " + playbackDuration + " seconds");

                if (playbackDuration <= 0) {
                    Log.w(DRM_TAG, "License expired, attempting renewal...");
                    try {
                        keySetId = helper.renewLicense(keySetId);
                        cacheKeySetId(keySetId);
                        Log.d(DRM_TAG, "✓ License renewed successfully");
                        byte[] finalKeySetId = keySetId;
                        runOnUiThread(() -> buildAndPlayMediaSource(videoUrl, licenseUrl, authToken, finalKeySetId));
                    } catch (Exception renewError) {
                        Log.e(DRM_TAG, "✗ License renewal failed, acquiring new license", renewError);
                        helper.releaseLicense(keySetId);
                        clearCachedKeySetId();
                        acquireNewLicense(videoUrl, licenseUrl, authToken);
                    }
                } else {
                    Log.d(DRM_TAG, "✓ Using valid cached license (playback time: " + playbackDuration + "s)");
                    byte[] finalKeySetId1 = keySetId;
                    runOnUiThread(() -> buildAndPlayMediaSource(videoUrl, licenseUrl, authToken, finalKeySetId1));
                }
            } catch (Exception e) {
                Log.e(DRM_TAG, "Error checking cached license validity", e);
                clearCachedKeySetId();
                acquireNewLicense(videoUrl, licenseUrl, authToken);
            } finally {
                helper.release();
            }
        }

        @UnstableApi
        private void acquireNewLicense(String videoUrl, String licenseUrl, String authToken) {
            Log.d(DRM_TAG, "Acquiring new offline license...");

            // Get DRM init data from manifest
            getDrmInitDataFromManifest(videoUrl, authToken, new DrmInitDataCallback() {
                @Override
                public void onSuccess(DrmInitData drmInitData) {
                    Log.d(DRM_TAG, "DrmInitData retrieved successfully, acquiring license...");
                    OfflineLicenseHelper helper = buildOfflineLicenseHelper(licenseUrl, authToken);

                    try {
                        // FIXED: Media3 1.4.1 downloadLicense() requires Format, not DrmInitData
                        // Create a Format object that contains the DRM init data
                        Format format = new Format.Builder()
                                .setDrmInitData(drmInitData)
                                .build();

                        Log.d(DRM_TAG, "Format created with DRM init data, downloading license...");
                        byte[] newKeySetId = helper.downloadLicense(format);
                        cacheKeySetId(newKeySetId);
                        Log.d(DRM_TAG, "✓ New license acquired and cached successfully");
                        Log.d(DRM_TAG, "KeySetId length: " + newKeySetId.length + " bytes");

                        runOnUiThread(() -> buildAndPlayMediaSource(videoUrl, licenseUrl, authToken, newKeySetId));
                    } catch (Exception e) {
                        Log.e(DRM_TAG, "✗ Failed to acquire license, falling back to online mode", e);
                        runOnUiThread(() -> buildAndPlayMediaSource(videoUrl, licenseUrl, authToken, null));
                    } finally {
                        helper.release();
                    }
                }

                @Override
                public void onError(Exception e) {
                    Log.e(DRM_TAG, "✗ Failed to get DrmInitData, using online playback", e);
                    runOnUiThread(() -> buildAndPlayMediaSource(videoUrl, licenseUrl, authToken, null));
                }
            });
        }


        @UnstableApi
        private void getDrmInitDataFromManifest(String videoUrl, String authToken, DrmInitDataCallback callback) {
            Log.d(DRM_TAG, "Fetching DRM init data from manifest: " + videoUrl);

            new Thread(() -> {
                // Cookie-auth (#3095/#3145): this manifest fetch also hits the gated path, so make
                // sure the signed cookie exists first. No-op for non-gated (prod) URLs.
                PlaybackSignatureManager.get().ensureSignedBlocking(videoUrl);
                DefaultHttpDataSource.Factory httpDataSourceFactory = new DefaultHttpDataSource.Factory();
                androidx.media3.datasource.DataSource dataSource = httpDataSourceFactory.createDataSource();

                String playbackCookie = PlaybackSignatureManager.get().cookieHeaderFor(videoUrl);
                if (playbackCookie != null) {
                    ((DefaultHttpDataSource) dataSource).setRequestProperty("Cookie", playbackCookie);
                }

                if (authToken != null && !authToken.isEmpty()) {
                    ((DefaultHttpDataSource) dataSource).setRequestProperty("X-AxDRM-Message", authToken);
                    Log.d(DRM_TAG, "Added X-AxDRM-Message header to manifest request");
                }

                try {
                    // Load the DASH manifest
                    DashManifest manifest = DashUtil.loadManifest(dataSource, Uri.parse(videoUrl));
                    Log.d(DRM_TAG, "Manifest loaded successfully");

                    // Get the first period
                    Period period = manifest.getPeriod(0);

                    if (period == null) {
                        throw new Exception("No periods found in manifest");
                    }

                    // Load format with DRM init data from the period
                    Format format = DashUtil.loadFormatWithDrmInitData(dataSource, period);
                    Log.d(DRM_TAG, "Format loaded from period");

                    if (format == null) {
                        throw new Exception("No format found in period");
                    }

                    if (format.drmInitData != null) {
                        Log.d(DRM_TAG, "✓ Found DRM init data (scheme count: " + format.drmInitData.schemeDataCount + ")");
                        callback.onSuccess(format.drmInitData);
                    } else {
                        Log.e(DRM_TAG, "✗ No DRM init data found even after loading init segment");
                        callback.onError(new Exception("No DRM init data found"));
                    }
                } catch (Exception e) {
                    Log.e(DRM_TAG, "Error loading manifest or DRM init data", e);
                    callback.onError(e);
                }
            }).start();
        }

        private void addSubtitlesToMediaItem(MediaItem.Builder builder) {
            ImmutableList.Builder<MediaItem.SubtitleConfiguration> subsBuilder = ImmutableList.builder();

            if (currentVideoLibrary != null) {
                // === OLD FORMAT (properties array) ===
                JsonArray properties = currentVideoLibrary.getAsJsonArray("properties");
                if (properties != null) {
                    for (JsonElement prop : properties) {
                        if (prop.isJsonObject()) {
                            JsonObject obj = prop.getAsJsonObject();
                            JsonElement nameElem = obj.get("name");
                            if (nameElem != null && "subtitles".equals(nameElem.getAsString())) {
                                JsonElement valueElem = obj.get("value");
                                if (valueElem != null && valueElem.isJsonPrimitive()) {
                                    String value = valueElem.getAsString();
                                    String[] tracks = value.split(";");
                                    for (String track : tracks) {
                                        String[] parts = track.split(",");
                                        if (parts.length >= 2) {
                                            subsBuilder.add(new MediaItem.SubtitleConfiguration.Builder(Uri.parse(parts[0]))
                                                    .setMimeType(MimeTypes.TEXT_VTT)
                                                    .setLanguage(parts[1])
                                                    .setSelectionFlags(androidx.media3.common.C.SELECTION_FLAG_DEFAULT)
                                                    .build());
                                        }
                                    }
                                    hasSubtitles = true;
                                    Log.d(TAG, "Added " + tracks.length + " subtitle track(s)");
                                    break;
                                }
                            }
                        }
                    }
                }

                // If your frontend ever starts sending subtitles in a new way, you can add it here later
            }

            builder.setSubtitleConfigurations(subsBuilder.build());
        }


        @UnstableApi
        /** WebView.evaluateJavascript returns a JSON-encoded string ("..."/"null"); unwrap it. */
        private static String unquoteJsString(String v) {
            if (v == null || v.equals("null")) return "";
            if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"")) {
                v = v.substring(1, v.length() - 1);
            }
            return v.replace("\\\"", "\"").replace("\\\\", "\\");
        }

        /** Periodically read the STB JWT from the WebView's localStorage and cache it in the signer. */
        private void startJwtSync() {
            Runnable r = new Runnable() {
                @Override
                public void run() {
                    try {
                        webView.evaluateJavascript(
                                "(window.localStorage && localStorage.getItem('token')) || ''",
                                value -> PlaybackSignatureManager.get().setJwt(unquoteJsString(value)));
                    } catch (Exception ignored) {
                        // WebView may be paused during playback; the cached value persists.
                    }
                    jwtSyncHandler.postDelayed(this, 5000);
                }
            };
            jwtSyncHandler.postDelayed(r, 1200);
        }

        private void buildAndPlayMediaSource(String videoUrl, String licenseUrl, String authToken, byte[] keySetId) {
            boolean isHls = currentStreamType.equals("hls");
            Log.d(TAG, "Building media source... (type: " + currentStreamType + ")");

            MediaItem.Builder builder = new MediaItem.Builder()
                    .setUri(videoUrl);

            if (isHls) {
                // HLS stream — no DRM
                builder.setMimeType(MimeTypes.APPLICATION_M3U8);
                Log.d(TAG, "Configured as HLS stream");
            } else {
                // DASH stream — with Widevine DRM
                builder.setMimeType(MimeTypes.APPLICATION_MPD);

                if (keySetId != null) {
                    Log.d(DRM_TAG, "Using OFFLINE license mode (cached keySetId)");
                } else {
                    Log.d(DRM_TAG, "Using ONLINE license mode (streaming)");
                }

                Map<String, String> headers = new HashMap<>();
                if (authToken != null && !authToken.isEmpty()) {
                    headers.put("X-AxDRM-Message", authToken);
                    Log.d(DRM_TAG, "Added X-AxDRM-Message header to DRM request");
                }

                MediaItem.DrmConfiguration.Builder drmBuilder = new MediaItem.DrmConfiguration.Builder(WIDEVINE_UUID)
                        .setLicenseUri(licenseUrl)
                        .setLicenseRequestHeaders(headers)
                        .setMultiSession(false);

                if (keySetId != null) {
                    drmBuilder.setKeySetId(keySetId);
                    Log.d(DRM_TAG, "KeySetId attached to media item");
                }

                builder.setDrmConfiguration(drmBuilder.build());
            }

            // Add subtitles if available
            addSubtitlesToMediaItem(builder);

            MediaItem mediaItem = builder.build();

            // Create the appropriate media source.
            // Cookie-auth (#3095/#3145): wrap the HTTP factory so ExoPlayer's manifest/segment/key
            // fetches carry the signed media cookie. Pass-through for non-gated (prod) URLs.
            HttpDataSource.Factory httpDataSourceFactory =
                    new SigningHttpDataSourceFactory(new DefaultHttpDataSource.Factory(), licenseUrl, authToken);
            MediaSource mediaSource;
            if (isHls) {
                mediaSource = new HlsMediaSource.Factory(httpDataSourceFactory)
                        .createMediaSource(mediaItem);
            } else {
                mediaSource = new DashMediaSource.Factory(httpDataSourceFactory)
                        .createMediaSource(mediaItem);
            }

            Log.d(TAG, "Media source created, preparing player...");
            exoPlayer.setMediaSource(mediaSource);
            exoPlayer.prepare();
            exoPlayer.play();

            Log.d(TAG, "✓ Playback started successfully (" + currentStreamType + ")");
        }
        @UnstableApi
        private OfflineLicenseHelper buildOfflineLicenseHelper(String licenseUrl, String authToken) {
            Log.d(DRM_TAG, "Building OfflineLicenseHelper...");

            DefaultHttpDataSource.Factory httpDataSourceFactory = new DefaultHttpDataSource.Factory();
            HttpMediaDrmCallback drmCallback = new HttpMediaDrmCallback(licenseUrl, httpDataSourceFactory);

            if (authToken != null && !authToken.isEmpty()) {
                drmCallback.setKeyRequestProperty("X-AxDRM-Message", authToken);
                Log.d(DRM_TAG, "DRM callback configured with auth token");
            }

            DefaultDrmSessionManager drmSessionManager = new DefaultDrmSessionManager.Builder()
                    .setUuidAndExoMediaDrmProvider(WIDEVINE_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
                    .setMultiSession(false)
                    .build(drmCallback);

            return new OfflineLicenseHelper(drmSessionManager, new DrmSessionEventListener.EventDispatcher());
        }


        private byte[] getCachedKeySetId() {
            if (drmPrefs == null) {
                Log.w(DRM_TAG, "DRM preferences not initialized");
                return null;
            }

            String base64 = drmPrefs.getString(DRM_KEY_SET_ID, null);

            if (base64 != null) {
                byte[] keySetId = Base64.decode(base64, Base64.DEFAULT);
                Log.d(DRM_TAG, "Retrieved cached keySetId (" + keySetId.length + " bytes)");
                return keySetId;
            } else {
                Log.d(DRM_TAG, "No cached keySetId found in storage");
                return null;
            }
        }

        private void cacheKeySetId(byte[] keySetId) {
            if (drmPrefs == null || keySetId == null) {
                Log.w(DRM_TAG, "Cannot cache keySetId - preferences or keySetId is null");
                return;
            }

            String base64 = Base64.encodeToString(keySetId, Base64.DEFAULT);
            drmPrefs.edit().putString(DRM_KEY_SET_ID, base64).apply();
            Log.d(DRM_TAG, "✓ KeySetId cached successfully (" + keySetId.length + " bytes)");
        }

        private void clearCachedKeySetId() {
            if (drmPrefs != null) {
                drmPrefs.edit().remove(DRM_KEY_SET_ID).apply();
                Log.d(DRM_TAG, "✓ Cached keySetId cleared from storage");
            }
        }

        /**
         * Logs a detailed, human-readable breakdown of a playback failure so we can tell
         * exactly WHAT failed and WHICH url returned the bad response (e.g. a 404 manifest,
         * segment or subtitle url). ExoPlayer wraps the real cause, so we walk the cause
         * chain and pull the failing url + http status straight out of the data-source
         * exception rather than relying on the generic "Source error" message.
         */
        @UnstableApi
        private void logPlaybackError(androidx.media3.common.PlaybackException error) {
            Log.e(TAG, "==================== PLAYBACK ERROR ====================");
            Log.e(TAG, "Error code   : " + error.errorCode + " (" + error.getErrorCodeName() + ")");
            Log.e(TAG, "Message      : " + error.getMessage());
            Log.e(TAG, "Context      : videoId=" + currentVideoId
                    + " | streamType=" + currentStreamType
                    + " | isLive=" + currentIsLive);
            Log.e(TAG, "Playing URL  : " + currentVideoUrl);
            Log.e(TAG, "License URL  : " + currentLicenseUrl);

            // Walk the cause chain to find the underlying HTTP failure (the real culprit).
            boolean foundHttpCause = false;
            Throwable cause = error.getCause();
            while (cause != null) {
                if (cause instanceof HttpDataSource.InvalidResponseCodeException) {
                    HttpDataSource.InvalidResponseCodeException httpError =
                            (HttpDataSource.InvalidResponseCodeException) cause;
                    Log.e(TAG, "-------------------------------------------------------");
                    Log.e(TAG, "HTTP FAILURE detected:");
                    Log.e(TAG, "  Response code : " + httpError.responseCode
                            + " " + httpError.responseMessage);
                    Log.e(TAG, "  Failing URL   : " + httpError.dataSpec.uri);
                    Log.e(TAG, "  Response hdrs : " + httpError.headerFields);
                    foundHttpCause = true;
                    break;
                } else if (cause instanceof HttpDataSource.HttpDataSourceException) {
                    HttpDataSource.HttpDataSourceException httpError =
                            (HttpDataSource.HttpDataSourceException) cause;
                    Log.e(TAG, "-------------------------------------------------------");
                    Log.e(TAG, "HTTP/NETWORK FAILURE detected:");
                    Log.e(TAG, "  Type          : " + cause.getClass().getSimpleName());
                    Log.e(TAG, "  Failing URL   : " + httpError.dataSpec.uri);
                    Log.e(TAG, "  Reason        : " + cause.getMessage());
                    foundHttpCause = true;
                    break;
                }
                cause = cause.getCause();
            }

            if (!foundHttpCause) {
                Log.e(TAG, "No HTTP cause in chain - root cause: "
                        + (error.getCause() != null ? error.getCause().toString() : "unknown"));
            }
            Log.e(TAG, "=======================================================", error);
        }

        @UnstableApi
        private boolean isDrmExpirationError(androidx.media3.common.PlaybackException error) {
            // UPDATED: Changed from ExoPlaybackException to PlaybackException
            if (error instanceof ExoPlaybackException) {
                ExoPlaybackException exoError = (ExoPlaybackException) error;
                if (exoError.type == ExoPlaybackException.TYPE_RENDERER) {
                    Throwable cause = exoError.getCause();
                    boolean isExpired = cause instanceof DrmSession.DrmSessionException &&
                            cause.getCause() instanceof KeysExpiredException;

                    if (isExpired) {
                        Log.w(DRM_TAG, "DRM keys expired - license needs refresh");
                    }
                    return isExpired;
                }
            }
            return false;
        }

        private void stopPlayback() {
            try {
                // CHANGE: Finalize watch time before stopping
                stopAccumulatingWatchTime();

                // Cookie-auth (#3095/#3145): stop the cookie-refresh timer for this playback.
                PlaybackSignatureManager.get().stop();
                remainingHandler.removeCallbacks(remainingUpdater);  // #3151: stop remaining-time updates

                exoPlayer.stop();
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                playerView.setVisibility(View.GONE);

                // Hide live overlay & re-enable standard controller for next play
                hideLiveOverlay();
                playerView.setUseController(true);
                currentIsLive = false;

                // CHANGE: Send tracked data to web via JS bridge
                if (currentVideoId != null && webView != null) {
                    long watchedSeconds = watchedTimeMillis / 1000;  // Convert ms to seconds
                    String json = "{\"videoId\":\"" + currentVideoId + "\",\"watchedTime\":" + watchedSeconds + "}";
                    Log.d(TAG, "Sending video progress JSON: " + json);

                    webView.evaluateJavascript("javascript:handleVideoProgress('" + json + "');", new ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String value) {
                            if (value == null || value.equals("null")) {
                                Log.e(TAG, "JS evaluation failed or function not found");
                            } else {
                                Log.d(TAG, "JS evaluation result: " + value);
                            }
                        }
                    });
                }

                webView.setVisibility(View.VISIBLE);
                webView.onResume();
                // Restore D-pad focus to the WebView. On a failed playback the ExoPlayer view never
                // took focus, so without this the WebView stays unfocused and the remote appears dead.
                webView.post(new Runnable() {
                    @Override public void run() { webView.requestFocus(); }
                });
                hasSubtitles = false;
                isRetryingPlayback = false;
                // CHANGE: Reset tracking vars
                currentVideoId = null;
                watchedTimeMillis = 0;
            } catch (Exception e) {
                Log.e(TAG, "Stop error", e);
            }
        }

        // CHANGE: New method to start accumulating time
        private void startAccumulatingWatchTime() {
            if (!isActivelyPlaying) {
                lastPlayTimestamp = System.currentTimeMillis();
                isActivelyPlaying = true;
                Log.d(TAG, "Started accumulating watch time");
            }
        }

        // CHANGE: New method to stop and add delta
        private void stopAccumulatingWatchTime() {
            if (isActivelyPlaying) {
                long currentTime = System.currentTimeMillis();
                watchedTimeMillis += (currentTime - lastPlayTimestamp);
                isActivelyPlaying = false;
                Log.d(TAG, "Stopped accumulating watch time. Current total: " + (watchedTimeMillis / 1000) + "s");
            }
        }

        @Override
        public void onBackPressed() {
            if (playerView.getVisibility() == View.VISIBLE) {
                Log.d(TAG, "Back pressed - stopping video playback");
                stopPlayback();
            } else if (webView.canGoBack()) {
                Log.d(TAG, "Back pressed - navigating WebView back");
                webView.goBack();
            } else {
                Log.d(TAG, "Back pressed - exiting app");
                super.onBackPressed();
            }
        }

        @Override
        protected void onPause() {
            super.onPause();
            if (exoPlayer != null) {
                Log.d(TAG, "Activity paused - pausing playback");
                exoPlayer.pause();
                // CHANGE: Pause accumulation on app pause
                stopAccumulatingWatchTime();
            }
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }

        @Override
        protected void onResume() {
            super.onResume();
            // CHANGE: If player was playing, resume accumulation (but actual play handled by ExoPlayer)
            if (exoPlayer != null && exoPlayer.isPlaying()) {
                startAccumulatingWatchTime();
            }
        }

        @Override
        protected void onDestroy() {
            super.onDestroy();
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            stopLiveViewerPolling();
            if (liveViewerExecutor != null) {
                liveViewerExecutor.shutdownNow();
                liveViewerExecutor = null;
            }
            if (exoPlayer != null) {
                Log.d(TAG, "Activity destroyed - releasing ExoPlayer");
                exoPlayer.release();
            }
        }

        @UnstableApi
        @Override
        public boolean dispatchKeyEvent(KeyEvent event) {
            if (playerView.getVisibility() == View.VISIBLE && exoPlayer != null) {
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    if (event.getKeyCode() == KeyEvent.KEYCODE_VOLUME_UP || event.getKeyCode() == KeyEvent.KEYCODE_VOLUME_DOWN) {
                        float delta = (event.getKeyCode() == KeyEvent.KEYCODE_VOLUME_UP) ? 0.1f : -0.1f;
                        currentVolume = Math.max(0f, Math.min(1f, currentVolume + delta));
                        exoPlayer.setVolume(currentVolume);
                        if (currentIsLive) showLiveControls();
                        else playerView.showController();
                        return true;
                    }
                    if (currentIsLive) {
                        if (handleLiveDpad(event)) return true;
                    } else {
                        int kc = event.getKeyCode();
                        // LEFT/RIGHT = 10s seek back/forward (#3151), like Hotstar — unless the user is
                        // navigating the top buttons or actively scrubbing the seek bar.
                        if (kc == KeyEvent.KEYCODE_DPAD_LEFT || kc == KeyEvent.KEYCODE_DPAD_RIGHT) {
                            View f = playerView.findFocus();
                            boolean onNavButton = f != null && (f.getId() == R.id.player_btn_quality
                                    || f.getId() == R.id.player_btn_audiosubs);
                            boolean onSeekBar = f != null && f.getId() == androidx.media3.ui.R.id.exo_progress;
                            if (!onNavButton && !onSeekBar) {
                                if (kc == KeyEvent.KEYCODE_DPAD_LEFT) exoPlayer.seekBack();
                                else exoPlayer.seekForward();
                                playerView.showController();
                                return true;
                            }
                        }
                        // No on-screen play button (#3151): OK toggles play/pause when controls are hidden.
                        if (kc == KeyEvent.KEYCODE_DPAD_CENTER && !playerView.isControllerFullyVisible()) {
                            togglePlay();
                            playerView.showController();
                            return true;
                        }
                        playerView.showController();  // Show on any key
                    }
                }
                if (currentIsLive) {
                    // Let the focused live overlay button receive the key
                    return super.dispatchKeyEvent(event);
                }
                return playerView.dispatchKeyEvent(event) || super.dispatchKeyEvent(event);
            }
            return super.dispatchKeyEvent(event);
        }

        // Helper method for readable log output
        private String getPlaybackStateName(int state) {
            switch (state) {
                case Player.STATE_IDLE: return "IDLE";
                case Player.STATE_BUFFERING: return "BUFFERING";
                case Player.STATE_READY: return "READY";
                case Player.STATE_ENDED: return "ENDED";
                default: return "UNKNOWN(" + state + ")";
            }
        }

        public class NativeBridge {
            @JavascriptInterface
            public String getPlatform() {
                return "android_tv";
            }
        }

        // =====================================================================
        // ===================== LIVE OVERLAY HELPERS ==========================
        // =====================================================================

        private void setupLiveOverlay() {
            liveOverlayRoot = findViewById(R.id.live_overlay_root);
            liveTopBar = findViewById(R.id.live_top_bar);
            liveBottomBar = findViewById(R.id.live_bottom_bar);
            liveCenterPlayLayer = findViewById(R.id.live_center_play_layer);
            liveEndedLayer = findViewById(R.id.live_ended_layer);
            liveBackBtn = findViewById(R.id.live_back_btn);
            livePlayPauseBtn = findViewById(R.id.live_play_pause_btn);
            liveVolumeBtn = findViewById(R.id.live_volume_btn);
            liveCenterPlayBtn = findViewById(R.id.live_center_play_btn);
            liveIndicatorBtn = findViewById(R.id.live_indicator_btn);
            liveEndedBackBtn = findViewById(R.id.live_ended_back_btn);
            liveTitleText = findViewById(R.id.live_title_text);
            liveTimeText = findViewById(R.id.live_time_text);
            liveEndedTitle = findViewById(R.id.live_ended_title);
            liveEndedChannel = findViewById(R.id.live_ended_channel);
            liveViewersCount = findViewById(R.id.live_viewers_count);
            liveViewersPill = findViewById(R.id.live_viewers_pill);

            // Pulse animation for the LIVE dot (mirrors web @keyframes live-pulse)
            liveDotPulse = new AlphaAnimation(1f, 0.4f);
            liveDotPulse.setDuration(800);
            liveDotPulse.setRepeatMode(Animation.REVERSE);
            liveDotPulse.setRepeatCount(Animation.INFINITE);
            liveDotPulse.setInterpolator(new LinearInterpolator());

            View.OnClickListener backListener = v -> onBackPressed();
            if (liveBackBtn != null) liveBackBtn.setOnClickListener(backListener);
            if (liveEndedBackBtn != null) liveEndedBackBtn.setOnClickListener(backListener);

            if (livePlayPauseBtn != null) {
                livePlayPauseBtn.setOnClickListener(v -> toggleLivePlayPause());
            }
            if (liveCenterPlayBtn != null) {
                liveCenterPlayBtn.setOnClickListener(v -> toggleLivePlayPause());
            }
            if (liveVolumeBtn != null) {
                liveVolumeBtn.setOnClickListener(v -> toggleLiveMute());
            }
            if (liveIndicatorBtn != null) {
                // No DVR seek wired in v1 — clicking LIVE pill is currently a no-op + reveals controls
                liveIndicatorBtn.setOnClickListener(v -> showLiveControls());
            }
        }

        @UnstableApi
        private void applyLiveModeUi(boolean isLive, JsonObject videoLibrary) {
            if (liveOverlayRoot == null) return;
            if (isLive) {
                playerView.setUseController(false);
                playerView.setFocusable(false);
                playerView.setFocusableInTouchMode(false);
                liveOverlayRoot.setVisibility(View.VISIBLE);
                if (liveEndedLayer != null) liveEndedLayer.setVisibility(View.GONE);
                if (liveCenterPlayLayer != null) liveCenterPlayLayer.setVisibility(View.GONE);
                populateLiveMetadata(videoLibrary);
                setLiveIndicatorAtEdge(true);
                showLiveControls();
                focusLivePlayPauseDeferred();
                startLiveViewerPolling();
            } else {
                playerView.setUseController(true);
                playerView.setFocusable(true);
                playerView.setFocusableInTouchMode(true);
                liveOverlayRoot.setVisibility(View.GONE);
                cancelLiveControlsAutoHide();
                stopLiveViewerPolling();
            }
        }

        private void focusLivePlayPauseDeferred() {
            if (livePlayPauseBtn == null) return;
            livePlayPauseBtn.post(() -> {
                boolean ok = livePlayPauseBtn.requestFocus();
                Log.d(TAG, "Live focus → play/pause: " + ok);
            });
        }

        private void populateLiveMetadata(JsonObject videoLibrary) {
            if (videoLibrary == null) return;
            String title = readStr(videoLibrary, "videoTitle");
            if (title.isEmpty()) title = readStr(videoLibrary, "title");
            String channel = readStr(videoLibrary, "channelName");
            int viewers = readInt(videoLibrary, "viewerCount", 0);
            if (liveTitleText != null) liveTitleText.setText(title);
            if (liveEndedTitle != null) liveEndedTitle.setText(title);
            if (liveEndedChannel != null) liveEndedChannel.setText(channel);
            updateLiveViewers(viewers);
        }

        private void updateLiveViewers(int viewers) {
            if (liveViewersPill == null || liveViewersCount == null) return;
            if (viewers > 0) {
                liveViewersCount.setText(String.valueOf(viewers));
                liveViewersPill.setVisibility(View.VISIBLE);
            } else {
                liveViewersPill.setVisibility(View.GONE);
            }
        }

        private void updateLivePlayPauseIcon(boolean isPlaying) {
            if (livePlayPauseBtn != null) {
                livePlayPauseBtn.setImageResource(isPlaying ? R.drawable.ic_live_pause : R.drawable.ic_live_play);
                livePlayPauseBtn.setContentDescription(isPlaying ? "Pause" : "Play");
            }
        }

        private void toggleLivePlayPause() {
            if (exoPlayer == null) return;
            if (exoPlayer.isPlaying()) exoPlayer.pause(); else exoPlayer.play();
            showLiveControls();
        }

        private void toggleLiveMute() {
            if (exoPlayer == null) return;
            boolean muted = exoPlayer.getVolume() == 0f;
            exoPlayer.setVolume(muted ? currentVolume : 0f);
            if (liveVolumeBtn != null) {
                liveVolumeBtn.setImageResource(muted ? R.drawable.ic_live_volume : R.drawable.ic_live_volume_mute);
            }
            showLiveControls();
        }

        private void setLiveIndicatorAtEdge(boolean atEdge) {
            if (liveIndicatorBtn == null) return;
            liveIndicatorBtn.clearAnimation();
            if (atEdge) {
                liveIndicatorBtn.setBackgroundResource(R.drawable.bg_live_pill_red);
                liveIndicatorBtn.setCompoundDrawablesWithIntrinsicBounds(R.drawable.dot_live_white, 0, 0, 0);
                if (liveTimeText != null) liveTimeText.setText("Live");
            } else {
                liveIndicatorBtn.setBackgroundResource(R.drawable.bg_live_pill_grey);
                liveIndicatorBtn.setCompoundDrawablesWithIntrinsicBounds(R.drawable.dot_live_grey, 0, 0, 0);
            }
        }

        private void showLiveControls() {
            if (!currentIsLive || liveTopBar == null || liveBottomBar == null) return;
            liveControlsVisible = true;
            liveTopBar.setVisibility(View.VISIBLE);
            liveBottomBar.setVisibility(View.VISIBLE);
            liveTopBar.animate().alpha(1f).setDuration(200).start();
            liveBottomBar.animate().alpha(1f).setDuration(200).start();
            scheduleLiveControlsAutoHide();
        }

        private void hideLiveControls() {
            if (liveTopBar == null || liveBottomBar == null) return;
            liveControlsVisible = false;
            liveTopBar.animate().alpha(0f).setDuration(200).withEndAction(() -> liveTopBar.setVisibility(View.INVISIBLE)).start();
            liveBottomBar.animate().alpha(0f).setDuration(200).withEndAction(() -> liveBottomBar.setVisibility(View.INVISIBLE)).start();
        }

        private void scheduleLiveControlsAutoHide() {
            cancelLiveControlsAutoHide();
            if (exoPlayer != null && exoPlayer.isPlaying()) {
                liveHideHandler.postDelayed(this::hideLiveControls, LIVE_AUTO_HIDE_MS);
            }
        }

        private void cancelLiveControlsAutoHide() {
            liveHideHandler.removeCallbacksAndMessages(null);
        }

        private void hideLiveOverlay() {
            if (liveOverlayRoot == null) return;
            liveOverlayRoot.setVisibility(View.GONE);
            cancelLiveControlsAutoHide();
            stopLiveViewerPolling();
        }

        private void showLiveEndedState() {
            if (liveEndedLayer == null) return;
            liveTopBar.setVisibility(View.GONE);
            liveBottomBar.setVisibility(View.GONE);
            if (liveCenterPlayLayer != null) liveCenterPlayLayer.setVisibility(View.GONE);
            liveEndedLayer.setVisibility(View.VISIBLE);
            if (liveEndedBackBtn != null) liveEndedBackBtn.requestFocus();
        }

        @UnstableApi
        private boolean handleLiveDpad(KeyEvent event) {
            int code = event.getKeyCode();
            // ENDED state: only BACK and OK act, all go back
            if (liveEndedLayer != null && liveEndedLayer.getVisibility() == View.VISIBLE) {
                if (code == KeyEvent.KEYCODE_BACK
                        || code == KeyEvent.KEYCODE_DPAD_CENTER
                        || code == KeyEvent.KEYCODE_ENTER) {
                    onBackPressed();
                    return true;
                }
                return false;
            }
            // BACK: first press hides visible controls; second press exits
            if (code == KeyEvent.KEYCODE_BACK) {
                if (liveControlsVisible) {
                    hideLiveControls();
                    return true;
                }
                return false; // bubble up to onBackPressed → stopPlayback
            }
            // Media keys
            if (code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                    || code == KeyEvent.KEYCODE_MEDIA_PLAY
                    || code == KeyEvent.KEYCODE_MEDIA_PAUSE) {
                toggleLivePlayPause();
                return true;
            }
            // OK: if controls hidden, reveal+pause; if visible, let focused button handle it
            if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
                if (!liveControlsVisible) {
                    showLiveControls();
                    if (livePlayPauseBtn != null) livePlayPauseBtn.requestFocus();
                    return true;
                }
                return false; // focused button handles click
            }
            // Any directional key reveals controls and lets focus traverse normally
            if (code == KeyEvent.KEYCODE_DPAD_UP
                    || code == KeyEvent.KEYCODE_DPAD_DOWN
                    || code == KeyEvent.KEYCODE_DPAD_LEFT
                    || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                if (!liveControlsVisible) {
                    showLiveControls();
                    if (livePlayPauseBtn != null) livePlayPauseBtn.requestFocus();
                    return true;
                }
                scheduleLiveControlsAutoHide();
                return false;
            }
            return false;
        }

        // Player UI (#3151): the transport/action buttons to dim when unfocused.
        private static final int[] PLAYER_CTRL_IDS = {
                androidx.media3.ui.R.id.exo_rew,
                androidx.media3.ui.R.id.exo_play_pause,
                androidx.media3.ui.R.id.exo_ffwd,
                androidx.media3.ui.R.id.exo_subtitle,
                androidx.media3.ui.R.id.exo_settings,
                androidx.media3.ui.R.id.exo_next
        };

        /** Attach focus listeners so the focused control is full-opacity and the rest are dimmed. */
        private void setupPlayerControlFocus(View controller) {
            for (int id : PLAYER_CTRL_IDS) {
                View b = controller.findViewById(id);
                if (b == null) continue;
                b.setAlpha(b.hasFocus() ? 1f : 0.45f);
                b.setOnFocusChangeListener((v, hasFocus) ->
                        v.animate().alpha(hasFocus ? 1f : 0.45f).setDuration(150).start());
            }
            forceSkipIcons(controller);
        }

        /** media3 overrides exo_rew/exo_ffwd icons; force our 10s-skip icons back (#3151). */
        private void forceSkipIcons(View controller) {
            if (controller == null) return;
            android.widget.ImageButton rew = controller.findViewById(androidx.media3.ui.R.id.exo_rew);
            if (rew != null) rew.setImageResource(R.drawable.ic_skip_back_10);
            android.widget.ImageButton ff = controller.findViewById(androidx.media3.ui.R.id.exo_ffwd);
            if (ff != null) ff.setImageResource(R.drawable.ic_skip_forward_10);
        }

        /** Re-assert dim state — media3 resets button alpha whenever it (re)shows the controls. */
        private void reapplyControlDim() {
            if (playerView == null) return;
            View controller = playerView.findViewById(androidx.media3.ui.R.id.exo_controller);
            if (controller == null) return;
            for (int id : PLAYER_CTRL_IDS) {
                View b = controller.findViewById(id);
                if (b != null) b.setAlpha(b.hasFocus() ? 1f : 0.45f);
            }
            forceSkipIcons(controller);
        }

        /** Player UI (#3151): our Settings menu — Quality (resolution) / Subtitles / Speed. */
        private void showPlayerSettingsMenu() {
            if (exoPlayer == null) return;
            androidx.appcompat.app.AlertDialog dialog =
                    new androidx.appcompat.app.AlertDialog.Builder(this, R.style.PlayerSettingsDialog)
                            .setTitle("Settings")
                            .setItems(new CharSequence[]{"Quality", "Audio", "Subtitles", "Speed"}, (d, which) -> {
                                if (which == 0) showQualityDialog();
                                else if (which == 1) showAudioDialog();
                                else if (which == 2) showSubtitlesDialog();
                                else showSpeedDialog();
                            })
                            .create();
            positionBottomRight(dialog);
            dialog.show();
        }

        /** Wire the top-right Quality / Audio&Subtitles buttons + center play hotspot
         *  (controller inflates lazily, so re-run each time controls become visible). */
        private void wireOptionButtons() {
            if (playerView == null) return;
            View c = playerView.findViewById(androidx.media3.ui.R.id.exo_controller);
            if (c == null) return;
            qualityButton = c.findViewById(R.id.player_btn_quality);
            if (qualityButton != null) qualityButton.setOnClickListener(v -> showQualityDialog());
            audioSubsButton = c.findViewById(R.id.player_btn_audiosubs);
            if (audioSubsButton != null) audioSubsButton.setOnClickListener(v -> showAudioSubtitlesMenu());
            // Invisible center play/pause hotspot: OK toggles playback; default focus (Hotstar-style).
            View play = c.findViewById(R.id.player_btn_playpause);
            if (play != null) {
                play.setOnClickListener(v -> togglePlay());
                if (openSettingsDialogs == 0) play.requestFocus();
            }
        }

        /** Combined "Audio & Subtitles" chooser → opens the Audio or Subtitles picker. */
        private void showAudioSubtitlesMenu() {
            if (exoPlayer == null) return;
            popupAnchor = audioSubsButton;
            androidx.appcompat.app.AlertDialog dialog =
                    new androidx.appcompat.app.AlertDialog.Builder(this, R.style.PlayerSettingsDialog)
                            .setTitle("Audio & Subtitles")
                            .setItems(new CharSequence[]{"Audio", "Subtitles"}, (d, which) -> {
                                if (which == 0) showAudioDialog();
                                else showSubtitlesDialog();
                            })
                            .create();
            positionBottomRight(dialog);
            dialog.show();
        }

        /** Video resolution picker (Auto + resolutions). Applies on selection; no OK/Cancel. */
        @OptIn(markerClass = UnstableApi.class)
        private void showQualityDialog() {
            if (exoPlayer == null) return;
            popupAnchor = qualityButton;
            java.util.List<CharSequence> labels = new java.util.ArrayList<>();
            java.util.List<androidx.media3.common.TrackGroup> groups = new java.util.ArrayList<>();
            java.util.List<Integer> idxs = new java.util.ArrayList<>();
            labels.add("Auto"); groups.add(null); idxs.add(-1);
            for (androidx.media3.common.Tracks.Group g : exoPlayer.getCurrentTracks().getGroups()) {
                if (g.getType() != androidx.media3.common.C.TRACK_TYPE_VIDEO) continue;
                for (int i = 0; i < g.length; i++) {
                    if (!g.isTrackSupported(i)) continue;
                    labels.add(qualityLabel(g.getTrackFormat(i)));
                    groups.add(g.getMediaTrackGroup());
                    idxs.add(i);
                }
            }
            int checked = overrideCheckedIndex(groups, idxs);
            showChoiceDialog("Quality", labels, checked, (d, which) -> {
                if (which == 0) applyTrackAuto(androidx.media3.common.C.TRACK_TYPE_VIDEO);
                else applyTrackOverride(androidx.media3.common.C.TRACK_TYPE_VIDEO, groups.get(which), idxs.get(which));
            });
        }

        /** Friendly resolution label: Low / SD / HD / Full HD / 4K. */
        @OptIn(markerClass = UnstableApi.class)
        private String qualityLabel(androidx.media3.common.Format format) {
            int h = format.height;
            if (h <= 0) return "Auto";
            if (h >= 2160) return "4K";
            if (h >= 1080) return "Full HD";
            if (h >= 720) return "HD";
            if (h >= 480) return "SD";
            return "Low";
        }

        /** Subtitle picker (Off + languages). Applies on selection; no OK/Cancel. */
        @OptIn(markerClass = UnstableApi.class)
        private void showSubtitlesDialog() {
            if (exoPlayer == null) return;
            popupAnchor = audioSubsButton;
            java.util.List<CharSequence> labels = new java.util.ArrayList<>();
            java.util.List<androidx.media3.common.TrackGroup> groups = new java.util.ArrayList<>();
            java.util.List<Integer> idxs = new java.util.ArrayList<>();
            labels.add("Off"); groups.add(null); idxs.add(-1);
            int checked = 0;
            for (androidx.media3.common.Tracks.Group g : exoPlayer.getCurrentTracks().getGroups()) {
                if (g.getType() != androidx.media3.common.C.TRACK_TYPE_TEXT) continue;
                for (int i = 0; i < g.length; i++) {
                    if (!g.isTrackSupported(i)) continue;
                    labels.add(subtitleLabel(g.getTrackFormat(i)));
                    groups.add(g.getMediaTrackGroup());
                    idxs.add(i);
                    if (g.isTrackSelected(i)) checked = labels.size() - 1;
                }
            }
            showChoiceDialog("Subtitles", labels, checked, (d, which) -> {
                if (which == 0) applyTrackOff(androidx.media3.common.C.TRACK_TYPE_TEXT);
                else applyTrackOverride(androidx.media3.common.C.TRACK_TYPE_TEXT, groups.get(which), idxs.get(which));
            });
        }

        /** Audio language picker. Applies on selection; no OK/Cancel. */
        @OptIn(markerClass = UnstableApi.class)
        private void showAudioDialog() {
            if (exoPlayer == null) return;
            popupAnchor = audioSubsButton;
            java.util.List<CharSequence> labels = new java.util.ArrayList<>();
            java.util.List<androidx.media3.common.TrackGroup> groups = new java.util.ArrayList<>();
            java.util.List<Integer> idxs = new java.util.ArrayList<>();
            int checked = 0;
            for (androidx.media3.common.Tracks.Group g : exoPlayer.getCurrentTracks().getGroups()) {
                if (g.getType() != androidx.media3.common.C.TRACK_TYPE_AUDIO) continue;
                for (int i = 0; i < g.length; i++) {
                    if (!g.isTrackSupported(i)) continue;
                    labels.add(audioLabel(g.getTrackFormat(i)));
                    groups.add(g.getMediaTrackGroup());
                    idxs.add(i);
                    if (g.isTrackSelected(i)) checked = labels.size() - 1;
                }
            }
            if (labels.isEmpty()) { labels.add("Default"); groups.add(null); idxs.add(-1); }
            showChoiceDialog("Audio", labels, checked, (d, which) -> {
                androidx.media3.common.TrackGroup grp = groups.get(which);
                if (grp != null) applyTrackOverride(androidx.media3.common.C.TRACK_TYPE_AUDIO, grp, idxs.get(which));
            });
        }

        private String audioLabel(androidx.media3.common.Format f) {
            if (f.label != null && !f.label.isEmpty()) return f.label;
            if (f.language != null && !f.language.isEmpty())
                return new java.util.Locale(f.language).getDisplayLanguage();
            return "Audio";
        }

        private String subtitleLabel(androidx.media3.common.Format f) {
            if (f.label != null && !f.label.isEmpty()) return f.label;
            if (f.language != null && !f.language.isEmpty())
                return new java.util.Locale(f.language).getDisplayLanguage();
            return "Subtitle";
        }

        @OptIn(markerClass = UnstableApi.class)
        private int overrideCheckedIndex(java.util.List<androidx.media3.common.TrackGroup> groups,
                                         java.util.List<Integer> idxs) {
            androidx.media3.common.TrackSelectionParameters p = exoPlayer.getTrackSelectionParameters();
            for (int k = 1; k < groups.size(); k++) {
                androidx.media3.common.TrackSelectionOverride o = p.overrides.get(groups.get(k));
                if (o != null && o.trackIndices.contains(idxs.get(k))) return k;
            }
            return 0;
        }

        @OptIn(markerClass = UnstableApi.class)
        private void applyTrackAuto(int type) {
            exoPlayer.setTrackSelectionParameters(exoPlayer.getTrackSelectionParameters().buildUpon()
                    .clearOverridesOfType(type).setTrackTypeDisabled(type, false).build());
        }

        @OptIn(markerClass = UnstableApi.class)
        private void applyTrackOff(int type) {
            exoPlayer.setTrackSelectionParameters(exoPlayer.getTrackSelectionParameters().buildUpon()
                    .clearOverridesOfType(type).setTrackTypeDisabled(type, true).build());
        }

        @OptIn(markerClass = UnstableApi.class)
        private void applyTrackOverride(int type, androidx.media3.common.TrackGroup group, int idx) {
            exoPlayer.setTrackSelectionParameters(exoPlayer.getTrackSelectionParameters().buildUpon()
                    .setTrackTypeDisabled(type, false)
                    .setOverrideForType(new androidx.media3.common.TrackSelectionOverride(group, idx))
                    .build());
        }

        /** Compact single-choice dialog — applies on selection, no OK/Cancel buttons. */
        private void showChoiceDialog(String title, java.util.List<CharSequence> labels, int checked,
                                      android.content.DialogInterface.OnClickListener onPick) {
            androidx.appcompat.app.AlertDialog dialog =
                    new androidx.appcompat.app.AlertDialog.Builder(this, R.style.PlayerSettingsDialog)
                            .setTitle(title)
                            .setSingleChoiceItems(labels.toArray(new CharSequence[0]), checked, (d, which) -> {
                                onPick.onClick(d, which);
                                d.dismiss();
                            })
                            .create();
            positionBottomRight(dialog);
            dialog.show();
        }

        /** Playback speed picker. */
        private void showSpeedDialog() {
            if (exoPlayer == null) return;
            final float[] speeds = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f};
            final CharSequence[] labels = {"0.5x", "0.75x", "Normal", "1.25x", "1.5x", "2x"};
            float current = exoPlayer.getPlaybackParameters().speed;
            int checked = 2; // Normal
            for (int i = 0; i < speeds.length; i++) {
                if (Math.abs(speeds[i] - current) < 0.01f) { checked = i; break; }
            }
            androidx.appcompat.app.AlertDialog dialog =
                    new androidx.appcompat.app.AlertDialog.Builder(this, R.style.PlayerSettingsDialog)
                            .setTitle("Speed")
                            .setSingleChoiceItems(labels, checked, (d, which) -> {
                                exoPlayer.setPlaybackSpeed(speeds[which]);
                                d.dismiss();
                            })
                            .create();
            positionBottomRight(dialog);
            dialog.show();
        }

        private int openSettingsDialogs = 0;
        private View qualityButton;
        private View audioSubsButton;
        private View popupAnchor;   // the top-right button a popup should drop below

        /** Anchor a player dialog just below its trigger button (Hotstar-style), compact, no dim. */
        private void positionBottomRight(android.app.Dialog dialog) {
            final View anchor = popupAnchor;
            // Apply window size/position AFTER show — the AlertDialog resets its width during show().
            dialog.setOnShowListener(dlg -> {
                android.view.Window w = dialog.getWindow();
                if (w == null) return;
                w.setDimAmount(0f);   // no full-screen dim — video/controls stay visible (YouTube-style)
                android.view.WindowManager.LayoutParams lp = w.getAttributes();
                float d = getResources().getDisplayMetrics().density;
                lp.width = (int) (210 * d);   // compact, but wide enough for language names
                if (anchor != null && anchor.isAttachedToWindow()) {
                    // Drop the popup directly beneath its button, right edges aligned.
                    int[] loc = new int[2];
                    anchor.getLocationOnScreen(loc);
                    int screenW = getResources().getDisplayMetrics().widthPixels;
                    w.setGravity(android.view.Gravity.TOP | android.view.Gravity.END);
                    lp.x = Math.max((int) (8 * d), screenW - (loc[0] + anchor.getWidth()));
                    lp.y = loc[1] + anchor.getHeight() + (int) (6 * d);
                } else {
                    w.setGravity(android.view.Gravity.TOP | android.view.Gravity.END);
                    lp.x = (int) (24 * d);
                    lp.y = (int) (72 * d);
                }
                w.setAttributes(lp);
            });
            // Keep the player controls on screen while any settings dialog is open.
            openSettingsDialogs++;
            if (playerView != null) { playerView.setControllerShowTimeoutMs(0); playerView.showController(); }
            dialog.setOnDismissListener(dlg -> {
                openSettingsDialogs--;
                if (openSettingsDialogs <= 0) {
                    openSettingsDialogs = 0;
                    if (playerView != null) { playerView.setControllerShowTimeoutMs(4000); playerView.showController(); }
                }
            });
        }

        /** Player UI (#3151): show remaining time (e.g. -1:44:56) on the right of the seek bar. */
        private void updateRemainingTime() {
            if (playerView == null || exoPlayer == null) return;
            android.widget.TextView tv = playerView.findViewById(R.id.player_remaining);
            if (tv == null) return;
            long dur = exoPlayer.getDuration();
            if (dur <= 0 || dur == androidx.media3.common.C.TIME_UNSET) { tv.setText(""); return; }
            long rem = Math.max(0, dur - exoPlayer.getCurrentPosition());
            tv.setText("-" + formatTime(rem));
        }

        /** Toggle play/pause (#3151 — the on-screen play button was removed). */
        private void togglePlay() {
            if (exoPlayer == null) return;
            if (exoPlayer.isPlaying()) exoPlayer.pause(); else exoPlayer.play();
        }

        private String formatTime(long ms) {
            long total = ms / 1000;
            long h = total / 3600, m = (total % 3600) / 60, s = total % 60;
            return h > 0
                    ? String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, s)
                    : String.format(java.util.Locale.US, "%d:%02d", m, s);
        }

        /** Player UI (#3151): show the title + a compact metadata line on the VOD controller. */
        private void bindPlayerMetadata() {
            if (playerView == null || currentVideoLibrary == null) return;
            android.widget.TextView titleView = playerView.findViewById(R.id.player_title);
            android.widget.TextView subtitleView = playerView.findViewById(R.id.player_subtitle);
            if (titleView != null) titleView.setText(readStr(currentVideoLibrary, "title"));
            if (subtitleView != null) {
                String sub = buildPlayerSubtitle(currentVideoLibrary);
                subtitleView.setText(sub);
                subtitleView.setVisibility(sub.isEmpty() ? View.GONE : View.VISIBLE);
            }
        }

        /** Build "Season 1 · Episode 1 · Category · Year · 23min" from whatever fields exist. */
        private String buildPlayerSubtitle(JsonObject lib) {
            java.util.List<String> parts = new java.util.ArrayList<>();
            String season = readStr(lib, "season_number");
            String episode = readStr(lib, "episode_number");
            if (!season.isEmpty() && !episode.isEmpty()) {
                parts.add("Season " + season + " · Episode " + episode);
            }
            String category = readStr(lib, "category");
            if (!category.isEmpty()) parts.add(category);
            String year = readStr(lib, "year");
            if (!year.isEmpty() && !"0".equals(year)) parts.add(year);
            String pg = readStr(lib, "pg_rating");
            if (!pg.isEmpty() && !"NA".equalsIgnoreCase(pg)) parts.add(pg);
            String duration = readStr(lib, "modifiedDuration");
            if (!duration.isEmpty() && !"NA".equalsIgnoreCase(duration)) parts.add(duration);
            return android.text.TextUtils.join("   ·   ", parts);
        }

        private String readStr(JsonObject obj, String key) {
            if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) return "";
            try { return obj.get(key).getAsString(); } catch (Exception e) { return ""; }
        }

        private int readInt(JsonObject obj, String key, int fallback) {
            if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) return fallback;
            try { return obj.get(key).getAsInt(); } catch (Exception e) { return fallback; }
        }

        /** Called by WebAppInterface bridge to refresh viewer count on the pill. */
        public void postLiveViewerCount(final int count) {
            runOnUiThread(() -> updateLiveViewers(count));
        }

        private void startLiveViewerPolling() {
            stopLiveViewerPolling();
            if (currentVideoId == null || currentVideoId.isEmpty()) return;
            if (liveViewerExecutor == null || liveViewerExecutor.isShutdown()) {
                liveViewerExecutor = Executors.newSingleThreadExecutor();
            }
            final String streamId = currentVideoId;
            final String url = buildLiveViewersUrl(streamId);
            if (url == null) {
                Log.w(TAG, "Skipping viewer poll — no API base URL available");
                return;
            }
            Log.d(TAG, "Live viewer polling started: " + url);
            Runnable tick = new Runnable() {
                @Override
                public void run() {
                    if (!currentIsLive) return;
                    if (liveViewerExecutor != null) {
                        liveViewerExecutor.submit(() -> fetchAndPostViewerCount(url));
                    }
                    liveViewerHandler.postDelayed(this, LIVE_VIEWER_POLL_MS);
                }
            };
            // First poll immediately, then on the cadence
            liveViewerHandler.post(tick);
        }

        private void stopLiveViewerPolling() {
            liveViewerHandler.removeCallbacksAndMessages(null);
        }

        private String buildLiveViewersUrl(String streamId) {
            if (webView == null) return null;
            String current = webView.getUrl();
            if (current == null || current.isEmpty()) return null;
            try {
                URL u = new URL(current);
                String origin = u.getProtocol() + "://" + u.getHost()
                        + (u.getPort() == -1 ? "" : ":" + u.getPort());
                return origin + "/api/v1/live/streams/" + streamId + "/viewers";
            } catch (Exception e) {
                Log.w(TAG, "Failed to derive API base from " + current, e);
                return null;
            }
        }

        private void fetchAndPostViewerCount(String url) {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);
                conn.setRequestProperty("Accept", "application/json");
                int code = conn.getResponseCode();
                if (code != HttpURLConnection.HTTP_OK) {
                    Log.w(TAG, "Viewer poll HTTP " + code);
                    return;
                }
                StringBuilder sb = new StringBuilder();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(conn.getInputStream()))) {
                    String line;
                    while ((line = r.readLine()) != null) sb.append(line);
                }
                JsonObject json = JsonParser.parseString(sb.toString()).getAsJsonObject();
                JsonObject data = json.has("data") && json.get("data").isJsonObject()
                        ? json.getAsJsonObject("data") : json;
                final int count = readInt(data, "count", 0);
                runOnUiThread(() -> updateLiveViewers(count));
            } catch (Exception e) {
                Log.w(TAG, "Viewer poll failed: " + e.getMessage());
            } finally {
                if (conn != null) conn.disconnect();
            }
        }

    }