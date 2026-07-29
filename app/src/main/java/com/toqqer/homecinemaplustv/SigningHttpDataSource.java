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

    public SigningHttpDataSource(HttpDataSource delegate) {
        this.delegate = delegate;
    }

    @Override
    public long open(DataSpec dataSpec) throws HttpDataSourceException {
        // Best-effort: ensureSignedBlocking never throws; a failed sign just means the delegate
        // open may 403 on dev, exactly as it does today. Prod URLs are ignored entirely.
        String url = dataSpec.uri.toString();
        PlaybackSignatureManager mgr = PlaybackSignatureManager.get();
        mgr.ensureSignedBlocking(url);
        // Attach the signed cookie explicitly (implicit CookieHandler sharing is unreliable for
        // __Secure-/SameSite cookies via DefaultHttpDataSource).
        String cookie = mgr.cookieHeaderFor(url);
        if (cookie != null) delegate.setRequestProperty("Cookie", cookie);
        return delegate.open(dataSpec);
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
