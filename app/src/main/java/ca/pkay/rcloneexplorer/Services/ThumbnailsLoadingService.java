package ca.pkay.rcloneexplorer.Services;

import android.app.IntentService;
import android.content.Intent;
import android.os.ResultReceiver;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import ca.pkay.rcloneexplorer.Items.RemoteItem;
import ca.pkay.rcloneexplorer.Rclone;
import ca.pkay.rcloneexplorer.util.FLog;

import java.util.concurrent.atomic.AtomicReference;

public class ThumbnailsLoadingService extends IntentService {

    private static final String TAG = "ThumbnailsLoadingSvc";
    public static final String REMOTE_ARG = "ca.pkay.rcexplorer.ThumbnailsLoadingService.REMOTE_ARG";

    // The server that thumbnails are loaded from right now, or null while
    // none runs. It is set when rclone has named its port, and it is taken
    // away before rclone is stopped.
    private static final AtomicReference<Server> RUNNING = new AtomicReference<>();

    private Rclone rclone;
    // The next three are read and written under synchronized (this):
    // onDestroy() runs on another thread than onHandleIntent().
    private Process process;
    private Server server;
    private boolean stopped;

    private static final class Server {
        final String remoteName;
        final String address;

        Server(String remoteName, String address) {
            this.remoteName = remoteName;
            this.address = address;
        }
    }

    public ThumbnailsLoadingService() {
        super("ca.pkay.rcexplorer.ThumbnailLoadingService");
    }

    /**
     * Where the thumbnails of a remote are loaded from at this moment. The
     * address changes with every start of the server, so it is asked for
     * when a thumbnail is fetched and is not kept.
     *
     * @return the address with its secret and without a slash at its end,
     *         such as "http://127.0.0.1:43210/secret/remote", or null
     *         while no server runs for this remote. The remote's name
     *         stands in it as {@link LocalServer#encodePath} writes it.
     */
    @Nullable
    public static String getAddress(@NonNull String remoteName) {
        Server running = RUNNING.get();
        if (running == null || !running.remoteName.equals(remoteName)) {
            return null;
        }
        return running.address;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        rclone = new Rclone(this);
    }

    @Override
    protected void onHandleIntent(@Nullable Intent intent) {
        if (intent == null) {
            return;
        }

        RemoteItem remote = intent.getParcelableExtra(REMOTE_ARG);
        ResultReceiver resultReceiver = intent.getParcelableExtra(LocalServer.RESULT_RECEIVER);
        try {
            // A new secret every time the server is started.
            String secret = LocalServer.newSecret();
            String hiddenPath = "/" + secret + '/' + remote.getName();
            Process started = rclone.serve(remote, "", hiddenPath);
            synchronized (this) {
                process = started;
                if (stopped && started != null) {
                    // onDestroy() came while rclone was being started
                    started.destroy();
                }
            }
            if (started == null) {
                return;
            }

            LocalServer.Output output = new LocalServer.Output(started.getErrorStream(), secret);
            int port = output.readPort();
            synchronized (this) {
                if (port > 0 && !stopped) {
                    server = new Server(remote.getName(), LocalServer.address(port, hiddenPath));
                    RUNNING.set(server);
                    // The list that started the server now asks for the
                    // thumbnails it could not load before.
                    LocalServer.tell(resultReceiver, LocalServer.STARTED, null);
                }
            }

            output.readToEnd();
            // rclone writes nothing more: it has ended or is ending.
            boolean endedByItself;
            synchronized (this) {
                endedByItself = !stopped;
            }
            forgetServer();
            int exitValue = 0;
            try {
                exitValue = started.waitFor();
            } catch (InterruptedException e) {
                FLog.e(TAG, "onHandleIntent: error waiting for process", e);
            }
            // What rclone wrote goes to the log file. It counts as an
            // error only if rclone ended by itself and reports one: a
            // server that was stopped is no error.
            if (!output.getLog().isEmpty()) {
                rclone.logOutput(output.getLog(), endedByItself && exitValue != 0);
            }
        } finally {
            forgetServer();
            LocalServer.tell(resultReceiver, LocalServer.ENDED, null);
        }
    }

    private synchronized void forgetServer() {
        if (server != null) {
            // Only if it is still this one: a later start of the service
            // may have put its own server here.
            RUNNING.compareAndSet(server, null);
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        synchronized (this) {
            stopped = true;
            // First no thumbnail is asked for at this server any more,
            // then rclone is stopped and its port is free for others.
            forgetServer();
            if (process != null) {
                process.destroy();
            }
        }
    }
}
