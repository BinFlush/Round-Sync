package ca.pkay.rcloneexplorer.Services;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URL;

/**
 * One fetch of a file from the thumbnail server on this device.
 *
 * An address of that server holds the server's secret, the remote's name
 * and the file's path. So the server is asked directly and never through a
 * proxy, no redirect is followed, and only the answer 200 counts.
 *
 * What this class reports about a failure never holds the address, and
 * neither does it pass on an error of the connection, whose text can hold
 * it: at its own log level, Glide writes the causes of a failed load to the
 * system log.
 */
final class ThumbnailFetch {

    /**
     * Where the thumbnails of a remote are loaded from at this moment.
     */
    interface Servers {

        /**
         * @return the server's address with its secret and without a slash
         *         at its end, or null while no server runs for this remote
         */
        @Nullable
        String getAddress(@NonNull String remoteName);
    }

    /**
     * A thumbnail could not be fetched. The message names the kind of
     * failure, and never the address.
     */
    static class Failure extends IOException {

        Failure(@NonNull String message) {
            super(message);
        }
    }

    /**
     * A thumbnail was asked for while no server runs for its remote.
     */
    static final class NoServer extends Failure {

        NoServer() {
            super("no thumbnail server is running");
        }
    }

    // For connecting and for every read, as in Glide's own loader.
    private static final int TIMEOUT_MILLISECONDS = 2500;

    private final Servers servers;
    private final String remoteName;
    private final String path;
    // The next two are used by one thread at a time. Glide can read the
    // content and call close() on another thread than the one that called
    // open().
    private HttpURLConnection connection;
    private InputStream content;
    private volatile boolean cancelled;

    /**
     * @param servers    where the server's address is asked for
     * @param remoteName the remote that holds the file
     * @param path       the file's path in the remote
     */
    ThumbnailFetch(@NonNull Servers servers, @NonNull String remoteName, @NonNull String path) {
        this.servers = servers;
        this.remoteName = remoteName;
        this.path = path;
    }

    /**
     * Asks the server for the file.
     *
     * @return the file's content. The caller reads it and then calls
     *         {@link #close()}.
     */
    @NonNull
    InputStream open() throws Failure {
        // The address changes with every start of the server, so it is
        // asked for now and not kept.
        String server = servers.getAddress(remoteName);
        if (server == null) {
            throw new NoServer();
        }
        if (cancelled) {
            throw new Failure("the thumbnail is not wanted any more");
        }
        try {
            URL url = new URL(server + '/' + LocalServer.encodePath(path));
            connection = (HttpURLConnection) url.openConnection(Proxy.NO_PROXY);
            connection.setConnectTimeout(TIMEOUT_MILLISECONDS);
            connection.setReadTimeout(TIMEOUT_MILLISECONDS);
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            // A connection of its own for every fetch: the server is
            // asked to close it after the answer.
            connection.setRequestProperty("Connection", "close");

            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new Failure("the thumbnail server answered " + status);
            }
            // rclone can have ended while this was under way, and its
            // port can belong to another program by now. So the address
            // is asked for a second time, and the answer counts only if
            // it is still the same.
            if (!server.equals(servers.getAddress(remoteName))) {
                throw new Failure("the thumbnail server has ended");
            }
            content = new Content(connection.getInputStream());
            return content;
        } catch (Failure e) {
            close();
            throw e;
        } catch (IOException | RuntimeException e) {
            close();
            throw notReached(e);
        }
    }

    /**
     * Ends the fetch and lets go of the connection. Not to be called while
     * another thread is in {@link #open()} or reads the content.
     */
    void close() {
        if (content != null) {
            try {
                content.close();
            } catch (IOException e) {
                // nothing more to be done with it
            }
            content = null;
        }
        if (connection != null) {
            connection.disconnect();
            connection = null;
        }
    }

    /**
     * Says that the thumbnail is not wanted any more. Can be called on any
     * thread. A fetch that is opened after this does not ask the server.
     */
    void cancel() {
        cancelled = true;
    }

    // Only the kind of the error is passed on. The error itself and its
    // text stay here: both can hold the address.
    @NonNull
    private static Failure notReached(@NonNull Exception e) {
        return new Failure("the thumbnail server was not reached (" + e.getClass().getSimpleName() + ")");
    }

    /**
     * The file's content as the server sends it. An error while it is read
     * is reported like one before it.
     */
    private static final class Content extends FilterInputStream {

        Content(@NonNull InputStream in) {
            super(in);
        }

        @Override
        public int read() throws IOException {
            try {
                return in.read();
            } catch (IOException | RuntimeException e) {
                throw notReached(e);
            }
        }

        @Override
        public int read(@NonNull byte[] buffer, int offset, int count) throws IOException {
            try {
                return in.read(buffer, offset, count);
            } catch (IOException | RuntimeException e) {
                throw notReached(e);
            }
        }

        @Override
        public long skip(long count) throws IOException {
            try {
                return in.skip(count);
            } catch (IOException | RuntimeException e) {
                throw notReached(e);
            }
        }

        @Override
        public int available() throws IOException {
            try {
                return in.available();
            } catch (IOException | RuntimeException e) {
                throw notReached(e);
            }
        }

        @Override
        public void close() throws IOException {
            try {
                in.close();
            } catch (IOException | RuntimeException e) {
                throw notReached(e);
            }
        }
    }
}
