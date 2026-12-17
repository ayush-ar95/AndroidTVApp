package com.toqqer.homecinemaplustv;

import android.net.Uri;

import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.datasource.TransferListener;

import java.util.List;
import java.util.Map;

/**
 * Thin wrapper around a real {@link HttpDataSource} that, for gated media URLs, obtains a signed
 * cookie ({@link PlaybackSignatureManager}) before opening the connection. Every other method is a
 * straight pass-through, and non-gated URLs (including all prod media) are opened unchanged.
 *
 * @see PlaybackSignatureManager
 */
@UnstableApi
public class SigningHttpDataSource implements HttpDataSource {

    private final HttpDataSource delegate;
    private final String licenseUrl;
    private final String authToken;

    public SigningHttpDataSource(HttpDataSource delegate) {
        this(delegate, null, null);
    }

    public SigningHttpDataSource(HttpDataSource delegate, String licenseUrl, String authToken) {
        this.delegate = delegate;
        this.licenseUrl = licenseUrl;
        this.authToken = authToken;
    }

    @Override
    public long open(DataSpec dataSpec) throws HttpDataSourceException {
        // Best-effort: ensureSignedBlocking never throws; a failed sign just means the delegate
        // open may 403 on dev, exactly as it does today. Prod URLs are ignored entirely.
        String url = dataSpec.uri.toString();
        android.util.Log.d("PlaybackSig", "SigningHDS.open url=" + url
                + " gated=" + PlaybackSignatureManager.isGatedMediaUrl(url));
        PlaybackSignatureManager mgr = PlaybackSignatureManager.get();
        mgr.ensureSignedBlocking(url);
        // Attach the signed cookie explicitly (implicit CookieHandler sharing is unreliable for
        // __Secure-/SameSite cookies via DefaultHttpDataSource).
        String cookie = mgr.cookieHeaderFor(url);
        if (cookie != null) delegate.setRequestProperty("Cookie", cookie);
        // HLS ClearKey: the #EXT-X-KEY key request hits the DRM license endpoint, which is NOT
        // gated media (gets no signing cookie) and requires the JWT auth token as a Bearer header.
        // Only the key request gets it; manifests and segments are unchanged.
        if (authToken != null && !authToken.isEmpty() && isClearKeyKeyRequest(dataSpec.uri)) {
            delegate.setRequestProperty("Authorization", "Bearer " + authToken);
            android.util.Log.d("PlaybackSig", "Attached Authorization: Bearer to license request");
        } else {
            // The delegate is reused for every request; don't let the token leak onto segments.
            delegate.clearRequestProperty("Authorization");
        }
        return delegate.open(dataSpec);
    }

    /**
     * True for the ClearKey key request. The playlist's #EXT-X-KEY URI does not have to equal the
     * licenseUrl the web app sends (OP #3410: licenseUrl is https://homecinemaplus.tv/api/drm/...
     * while the key URI is https://api.homecinemaplus.tv/api/api/drm/...), so match on the path
     * and require the same domain as licenseUrl (or a subdomain of it) so the token never goes to
     * a third-party host.
     */
    private boolean isClearKeyKeyRequest(Uri uri) {
        if (licenseUrl == null || licenseUrl.isEmpty()) return false;
        String path = uri.getPath();
        if (path == null || !path.contains("/drm/license/clearkey")) return false;
        if (!"https".equalsIgnoreCase(uri.getScheme())) return false;
        String host = uri.getHost();
        String licenseHost = Uri.parse(licenseUrl).getHost();
        if (host == null || licenseHost == null) return false;
        host = host.toLowerCase();
        licenseHost = licenseHost.toLowerCase();
        return host.equals(licenseHost)
                || host.endsWith("." + licenseHost)
                || licenseHost.endsWith("." + host);
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws HttpDataSourceException {
        return delegate.read(buffer, offset, length);
    }

    @Override
    public void close() throws HttpDataSourceException {
        delegate.close();
    }

    @Override
    public Uri getUri() {
        return delegate.getUri();
    }

    @Override
    public Map<String, List<String>> getResponseHeaders() {
        return delegate.getResponseHeaders();
    }

    @Override
    public void addTransferListener(TransferListener transferListener) {
        delegate.addTransferListener(transferListener);
    }

    @Override
    public void setRequestProperty(String name, String value) {
        delegate.setRequestProperty(name, value);
    }

    @Override
    public void clearRequestProperty(String name) {
        delegate.clearRequestProperty(name);
    }

    @Override
    public void clearAllRequestProperties() {
        delegate.clearAllRequestProperties();
    }

    @Override
    public int getResponseCode() {
        return delegate.getResponseCode();
    }
}
