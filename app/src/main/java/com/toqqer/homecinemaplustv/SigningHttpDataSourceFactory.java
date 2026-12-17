package com.toqqer.homecinemaplustv;

import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.HttpDataSource;

import java.util.Map;

/**
 * Wraps a delegate {@link HttpDataSource.Factory} (typically {@code DefaultHttpDataSource.Factory})
 * so every produced data source is a {@link SigningHttpDataSource}. Drop-in replacement at the
 * media-source construction site in {@code MainActivity.buildAndPlayMediaSource}.
 */
@UnstableApi
public class SigningHttpDataSourceFactory implements HttpDataSource.Factory {

    private final HttpDataSource.Factory delegate;
    private final String licenseUrl;
    private final String authToken;

    public SigningHttpDataSourceFactory(HttpDataSource.Factory delegate) {
        this(delegate, null, null);
    }

    public SigningHttpDataSourceFactory(HttpDataSource.Factory delegate, String licenseUrl, String authToken) {
        this.delegate = delegate;
        this.licenseUrl = licenseUrl;
        this.authToken = authToken;
    }

    @Override
    public HttpDataSource createDataSource() {
        return new SigningHttpDataSource(delegate.createDataSource(), licenseUrl, authToken);
    }

    @Override
    public HttpDataSource.Factory setDefaultRequestProperties(Map<String, String> defaultRequestProperties) {
        delegate.setDefaultRequestProperties(defaultRequestProperties);
        return this;
    }
}
