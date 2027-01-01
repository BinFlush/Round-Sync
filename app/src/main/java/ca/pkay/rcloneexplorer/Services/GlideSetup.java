package ca.pkay.rcloneexplorer.Services;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;

import com.bumptech.glide.Glide;
import com.bumptech.glide.GlideBuilder;
import com.bumptech.glide.Registry;
import com.bumptech.glide.annotation.GlideModule;
import com.bumptech.glide.module.AppGlideModule;

import java.io.InputStream;

/**
 * Sets up Glide for this app. Glide finds this class through its
 * annotation when it is first used.
 */
@GlideModule
public final class GlideSetup extends AppGlideModule {

    @Override
    public void applyOptions(@NonNull Context context, @NonNull GlideBuilder builder) {
        // At its own level Glide writes a line to the system log for a
        // load that fails, with the text of what was asked for, and the
        // errors behind it. For a picture on this device that text is
        // the file's path. At this level it writes neither.
        builder.setLogLevel(Log.ERROR);
    }

    @Override
    public void registerComponents(@NonNull Context context, @NonNull Glide glide, @NonNull Registry registry) {
        // The thumbnails of a remote's files are fetched by the app's own
        // loader.
        registry.append(Thumbnail.class, InputStream.class, new ThumbnailLoader.Factory());
    }
}
