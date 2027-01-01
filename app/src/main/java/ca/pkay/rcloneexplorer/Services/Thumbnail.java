package ca.pkay.rcloneexplorer.Services;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.load.Key;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Names the thumbnail of one file of a remote, for Glide. It holds the
 * remote and the path, and neither the port nor the secret of the server,
 * which are new at every start of the server. Glide keeps such objects: it
 * starts a request again later, and it hands an earlier object that is
 * equal to its loader. So the server's address is looked up at the moment
 * the picture is fetched, and the fetch fails while no server runs.
 *
 * A stored thumbnail is found again under the remote and the path after
 * the server has changed.
 */
public final class Thumbnail implements Key {

    private static final byte[] KEY_START =
            "ca.pkay.rcloneexplorer.Services.Thumbnail".getBytes(StandardCharsets.UTF_8);

    private final String remoteName;
    private final String path;

    /**
     * @param remoteName the remote that holds the file
     * @param path       the file's path in the remote
     */
    public Thumbnail(@NonNull String remoteName, @NonNull String path) {
        this.remoteName = remoteName;
        this.path = path;
    }

    @NonNull
    String getRemoteName() {
        return remoteName;
    }

    @NonNull
    String getPath() {
        return path;
    }

    /**
     * @return whether a server runs at this moment that the thumbnail can
     *         be fetched from
     */
    public boolean hasServer() {
        return ThumbnailsLoadingService.getAddress(remoteName) != null;
    }

    /**
     * @return whether a load failed with this cause because no server ran
     *         for the thumbnail's remote
     */
    public static boolean foundNoServer(@Nullable Throwable cause) {
        return cause instanceof ThumbnailFetch.NoServer;
    }

    // The name under which Glide stores the picture on the device.
    @Override
    public void updateDiskCacheKey(@NonNull MessageDigest messageDigest) {
        byte[] remote = remoteName.getBytes(StandardCharsets.UTF_8);
        messageDigest.update(KEY_START);
        // The length of the remote's name stands before it, so the same
        // letters, cut in another place, get another name.
        messageDigest.update(ByteBuffer.allocate(4).putInt(remote.length).array());
        messageDigest.update(remote);
        messageDigest.update(path.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public boolean equals(@Nullable Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Thumbnail)) {
            return false;
        }
        Thumbnail thumbnail = (Thumbnail) other;
        return remoteName.equals(thumbnail.remoteName) && path.equals(thumbnail.path);
    }

    @Override
    public int hashCode() {
        return 31 * remoteName.hashCode() + path.hashCode();
    }

    // At its own log level, Glide writes this text to the system log when
    // a load fails, so it names neither the remote nor the file.
    @NonNull
    @Override
    public String toString() {
        return "thumbnail";
    }
}
