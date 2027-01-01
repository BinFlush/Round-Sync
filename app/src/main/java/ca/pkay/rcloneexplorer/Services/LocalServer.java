package ca.pkay.rcloneexplorer.Services;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ResultReceiver;
import android.util.Base64;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the two services that run rclone's HTTP server on this device have
 * in common. The app plays audio and video from that server and loads
 * thumbnails from it.
 *
 * The server listens on 127.0.0.1 and is started with port 0: the system
 * gives rclone a free port at the moment rclone opens it. rclone names the
 * port in one line of its error output, such as
 *
 * NOTICE: remote: HTTP Server started on [http://127.0.0.1:43210/secret/]
 *
 * That line holds the secret that every address of the server starts with.
 * {@link Output} reads the line and keeps no line with the secret in it, so
 * none reaches a log.
 */
public final class LocalServer {

    /**
     * Intent extra: a ResultReceiver that is told about the server. It gets
     * {@link #STARTED} once rclone listens, and {@link #ENDED} when rclone
     * is not running or is being stopped, after STARTED or without it.
     * ENDED can come more than once. No message comes if the service is
     * stopped before it has taken up the start.
     */
    public static final String RESULT_RECEIVER = "ca.pkay.rcexplorer.LocalServer.RESULT_RECEIVER";

    /** rclone is listening. */
    public static final int STARTED = 1;

    /**
     * rclone is not running or is being stopped: it could not be started,
     * it ended by itself, or the service is stopping it. The server's
     * address is not to be used any more: soon nothing of this app
     * listens there.
     */
    public static final int ENDED = 0;

    /**
     * Comes with {@link #STARTED} where the receiver needs it: the server's
     * address with its secret, as a String without a slash at its end.
     */
    public static final String ADDRESS = "ca.pkay.rcexplorer.LocalServer.ADDRESS";

    // What stands unescaped in the path of an address, besides the letters
    // and digits of ASCII.
    private static final String PLAIN_IN_PATH = "-_.~$&+,/:;=@";
    private static final char[] HEX = "0123456789ABCDEF".toCharArray();

    private LocalServer() {
    }

    /**
     * Sends a message to the part of the app that started the server, if
     * it asked for messages.
     */
    static void tell(@Nullable ResultReceiver resultReceiver, int message, @Nullable Bundle data) {
        if (resultReceiver != null) {
            resultReceiver.send(message, data);
        }
    }

    /**
     * @return a new random secret that can stand in an address as it is
     */
    @NonNull
    static String newSecret() {
        byte[] values = new byte[16];
        new SecureRandom().nextBytes(values);
        return Base64.encodeToString(values, Base64.NO_PADDING | Base64.NO_WRAP | Base64.URL_SAFE);
    }

    /**
     * @param port       the port that rclone's server listens on
     * @param hiddenPath the path that the server was started with: a slash,
     *                   the secret and what follows it
     * @return the server's address, without a slash at its end
     */
    @NonNull
    static String address(int port, @NonNull String hiddenPath) {
        return "http://127.0.0.1:" + port + encodePath(hiddenPath);
    }

    /**
     * Writes a path as it stands in an address of rclone's server: every
     * byte of its UTF-8 form as %XX, except the letters and digits of
     * ASCII and - _ . ~ $ & + , / : ; = @
     *
     * These are the characters that Go, which rclone is written in, leaves
     * as they are in the path of an address (net/url in Go 1.26). It has
     * to be this set and no other. When a path arrives escaped in another
     * way, Go keeps it as it was sent beside its plain form, and rclone's
     * server then looks for its hidden path in both. The hidden path of
     * the thumbnail server ends with the remote's name, and a name with a
     * space or a letter beyond ASCII is not found in what was sent.
     */
    @NonNull
    static String encodePath(@NonNull String path) {
        StringBuilder encoded = new StringBuilder(path.length() + 16);
        for (byte b : path.getBytes(StandardCharsets.UTF_8)) {
            int c = b & 0xff;
            if (c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9'
                    || PLAIN_IN_PATH.indexOf(c) >= 0) {
                encoded.append((char) c);
            } else {
                encoded.append('%').append(HEX[c >> 4]).append(HEX[c & 15]);
            }
        }
        return encoded.toString();
    }

    /**
     * Takes the messages about one stream, on the thread that sends them.
     * It holds no part of a screen: the service keeps this object for as
     * long as the stream plays.
     */
    public static final class StreamReceiver extends ResultReceiver {

        // The server's address, or an empty text for the end.
        private final LinkedBlockingQueue<String> messages = new LinkedBlockingQueue<>();
        private final AtomicBoolean ended = new AtomicBoolean();

        public StreamReceiver() {
            super(null);
        }

        @Override
        protected void onReceiveResult(int resultCode, Bundle resultData) {
            String address = null;
            if (resultCode == STARTED && resultData != null) {
                address = resultData.getString(ADDRESS);
            }
            if (address == null || address.isEmpty()) {
                ended.set(true);
                messages.offer("");
            } else {
                messages.offer(address);
            }
        }

        /**
         * Waits for the server to start.
         *
         * @return its address with the secret, or null if rclone ended or
         *         did not start in this time
         */
        @Nullable
        public String awaitAddress(long milliseconds) throws InterruptedException {
            String address = messages.poll(milliseconds, TimeUnit.MILLISECONDS);
            return address == null || address.isEmpty() ? null : address;
        }

        /**
         * @return true once rclone is not running any more or is being
         *         stopped. Its port is free for others then, or soon
         *         will be.
         */
        public boolean hasEnded() {
            return ended.get();
        }
    }

    /**
     * A screen that shows thumbnails.
     */
    public interface ThumbnailScreen {

        /**
         * Called on the main thread when the thumbnail server that this
         * screen started is listening.
         */
        void onThumbnailServerStarted();
    }

    /**
     * Tells a screen that its thumbnail server has started. The service
     * keeps this object until rclone has ended, so the screen is held
     * weakly here and can be let go of before that.
     */
    public static final class StartedReceiver extends ResultReceiver {

        private final WeakReference<ThumbnailScreen> screen;

        public StartedReceiver(@NonNull ThumbnailScreen screen) {
            super(new Handler(Looper.getMainLooper()));
            this.screen = new WeakReference<>(screen);
        }

        @Override
        protected void onReceiveResult(int resultCode, Bundle resultData) {
            ThumbnailScreen screen = this.screen.get();
            if (resultCode == STARTED && screen != null) {
                screen.onThumbnailServerStarted();
            }
        }
    }

    /**
     * The error output of one run of rclone's HTTP server.
     */
    static final class Output {

        // What rclone writes beyond this is read, but not kept for the log.
        private static final int KEPT_CHARS = 64 * 1024;
        // A longer line is read to its end, but only this much of it is
        // looked at, and none of it is kept.
        static final int LINE_CHARS = 64 * 1024;

        private final BufferedReader reader;
        private final String secret;
        private final Pattern address;
        private final StringBuilder kept = new StringBuilder();
        // Whether the line that was read last is longer than LINE_CHARS.
        private boolean cut;

        /**
         * @param errorOutput rclone's error output
         * @param secret      the first part of the server's hidden path
         */
        Output(@NonNull InputStream errorOutput, @NonNull String secret) {
            if (secret.isEmpty()) {
                throw new IllegalArgumentException("no secret");
            }
            this.reader = new BufferedReader(new InputStreamReader(errorOutput, StandardCharsets.UTF_8));
            this.secret = secret;
            // Only this server knows the secret, so only its own address
            // is taken for the start line.
            this.address = Pattern.compile("http://127\\.0\\.0\\.1:([0-9]{1,5})/" + Pattern.quote(secret) + "/");
        }

        /**
         * Reads until rclone names the port it listens on.
         *
         * @return the port, or 0 if rclone ended without listening
         */
        int readPort() {
            String line;
            while ((line = readLine()) != null) {
                Matcher matcher = address.matcher(line);
                if (matcher.find()) {
                    int port = Integer.parseInt(matcher.group(1));
                    if (port > 0 && port <= 65535) {
                        return port;
                    }
                }
                keep(line);
            }
            return 0;
        }

        /**
         * Reads until rclone ends. Someone has to take what rclone writes,
         * or rclone stops and waits once the pipe is full.
         */
        void readToEnd() {
            String line;
            while ((line = readLine()) != null) {
                keep(line);
            }
            try {
                reader.close();
            } catch (IOException e) {
                // nothing left to read either way
            }
        }

        /**
         * @return what rclone wrote, without the lines that hold the secret
         */
        @NonNull
        String getLog() {
            return kept.toString();
        }

        /**
         * @return the next line, or its first LINE_CHARS characters, or
         *         null at the end of the output
         */
        @Nullable
        private String readLine() {
            StringBuilder line = new StringBuilder();
            cut = false;
            try {
                int next = reader.read();
                if (next == -1) {
                    return null;
                }
                while (next != -1 && next != '\n') {
                    if (line.length() < LINE_CHARS) {
                        line.append((char) next);
                    } else {
                        cut = true;
                    }
                    next = reader.read();
                }
            } catch (IOException e) {
                // Process.destroy() closes the stream: rclone was stopped.
                return null;
            }
            int length = line.length();
            if (!cut && length > 0 && line.charAt(length - 1) == '\r') {
                line.setLength(length - 1);
            }
            return line.toString();
        }

        private void keep(String line) {
            // A line that was cut is not kept: the cut can go through the
            // secret, and a part of it would not be recognised.
            if (!cut && !line.contains(secret) && kept.length() < KEPT_CHARS) {
                kept.append(line).append('\n');
            }
        }
    }
}
