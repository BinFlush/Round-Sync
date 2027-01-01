package ca.pkay.rcloneexplorer.Services;

import androidx.annotation.NonNull;

import com.bumptech.glide.Priority;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.Options;
import com.bumptech.glide.load.data.DataFetcher;
import com.bumptech.glide.load.model.ModelLoader;
import com.bumptech.glide.load.model.ModelLoaderFactory;
import com.bumptech.glide.load.model.MultiModelLoaderFactory;

import java.io.IOException;
import java.io.InputStream;

/**
 * Fetches the thumbnails of a remote's files for Glide, from the thumbnail
 * server on this device.
 *
 * Glide's own loader for addresses is not used for them. It leaves the
 * choice of a proxy to the system's settings, it follows redirects to other
 * addresses, and an error of its connection can hold the address, which
 * Glide, at its own log level, writes to the system log.
 * {@link ThumbnailFetch} does none of these.
 */
final class ThumbnailLoader implements ModelLoader<Thumbnail, InputStream> {

    @NonNull
    @Override
    public LoadData<InputStream> buildLoadData(@NonNull Thumbnail thumbnail, int width, int height,
                                               @NonNull Options options) {
        return new LoadData<>(thumbnail, new Fetcher(thumbnail));
    }

    @Override
    public boolean handles(@NonNull Thumbnail thumbnail) {
        return true;
    }

    static final class Factory implements ModelLoaderFactory<Thumbnail, InputStream> {

        @NonNull
        @Override
        public ModelLoader<Thumbnail, InputStream> build(@NonNull MultiModelLoaderFactory multiFactory) {
            return new ThumbnailLoader();
        }

        @Override
        public void teardown() {
            // nothing is held
        }
    }

    private static final class Fetcher implements DataFetcher<InputStream> {

        private final ThumbnailFetch fetch;

        Fetcher(@NonNull Thumbnail thumbnail) {
            fetch = new ThumbnailFetch(ThumbnailsLoadingService::getAddress,
                    thumbnail.getRemoteName(), thumbnail.getPath());
        }

        @Override
        public void loadData(@NonNull Priority priority, @NonNull DataCallback<? super InputStream> callback) {
            InputStream content;
            try {
                content = fetch.open();
            } catch (IOException e) {
                callback.onLoadFailed(e);
                return;
            }
            callback.onDataReady(content);
        }

        @Override
        public void cleanup() {
            fetch.close();
        }

        @Override
        public void cancel() {
            fetch.cancel();
        }

        @NonNull
        @Override
        public Class<InputStream> getDataClass() {
            return InputStream.class;
        }

        // The file comes from the remote, so Glide also stores it as it
        // was fetched.
        @NonNull
        @Override
        public DataSource getDataSource() {
            return DataSource.REMOTE;
        }
    }
}
