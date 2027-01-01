package ca.pkay.rcloneexplorer.Services;

import android.app.IntentService;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.ResultReceiver;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import ca.pkay.rcloneexplorer.BroadcastReceivers.ServeCancelAction;
import ca.pkay.rcloneexplorer.Items.RemoteItem;
import ca.pkay.rcloneexplorer.R;
import ca.pkay.rcloneexplorer.Rclone;
import ca.pkay.rcloneexplorer.util.FLog;
import ca.pkay.rcloneexplorer.util.NotificationUtils;


public class StreamingService extends IntentService {

    private static final String TAG = "StreamingService";
    public static final String SERVE_PATH_ARG = "ca.pkay.rcexplorer.streaming_service.arg1";
    public static final String REMOTE_ARG = "ca.pkay.rcexplorer.streaming_service.arg2";
    private final String CHANNEL_ID = "ca.pkay.rcexplorer.streaming_channel";
    private final String CHANNEL_NAME = "Streaming service";
    private final int PERSISTENT_NOTIFICATION_ID = 179;
    private Rclone rclone;
    // The next three are read and written under synchronized (this):
    // onDestroy() runs on another thread than onHandleIntent().
    private Process runningProcess;
    private ResultReceiver resultReceiver;
    private boolean stopped;

    /**
     * Creates an IntentService.  Invoked by your subclass's constructor.*
     */
    public StreamingService() {
        super("ca.pkay.rcexplorer.streamingservice");
    }

    @Override
    public void onCreate() {
        super.onCreate();
        setNotificationChannel();
        rclone = new Rclone(this);
    }

    @Override
    protected void onHandleIntent(@Nullable Intent intent) {
        if (intent == null) {
            return;
        }
        final String servePath = intent.getStringExtra(SERVE_PATH_ARG);
        final RemoteItem remote = intent.getParcelableExtra(REMOTE_ARG);
        final ResultReceiver resultReceiver = intent.getParcelableExtra(LocalServer.RESULT_RECEIVER);
        synchronized (this) {
            this.resultReceiver = resultReceiver;
        }

        int flags = 0;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags = PendingIntent.FLAG_IMMUTABLE;
        }
        Intent foregroundIntent = new Intent(this, StreamingService.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, foregroundIntent, flags);

        Intent cancelIntent = new Intent(this, ServeCancelAction.class);
        PendingIntent cancelPendingIntent = PendingIntent.getBroadcast(this, 0, cancelIntent, flags);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_streaming)
                .setContentTitle(getString(R.string.streaming_service_notification_title))
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(pendingIntent)
                .addAction(R.drawable.ic_cancel_download, getString(R.string.cancel), cancelPendingIntent);

        startForeground(PERSISTENT_NOTIFICATION_ID, builder.build());

        try {
            // A new secret for every stream. The server gives out the file
            // only at addresses that start with it.
            final String secret = LocalServer.newSecret();
            final Process process = rclone.serve(remote, servePath, "/" + secret);
            synchronized (this) {
                runningProcess = process;
                if (stopped && process != null) {
                    // onDestroy() came while rclone was being started
                    process.destroy();
                }
            }

            if (process != null) {
                LocalServer.Output output = new LocalServer.Output(process.getErrorStream(), secret);
                int port = output.readPort();
                synchronized (this) {
                    if (port > 0 && !stopped) {
                        Bundle data = new Bundle();
                        data.putString(LocalServer.ADDRESS, "http://127.0.0.1:" + port + "/" + secret);
                        LocalServer.tell(resultReceiver, LocalServer.STARTED, data);
                    }
                }
                output.readToEnd();
                // rclone writes nothing more: it has ended or is ending.
                // Asked before the end is reported, because the screen
                // answers that report by stopping this service.
                boolean endedByItself;
                synchronized (this) {
                    endedByItself = !stopped;
                }
                LocalServer.tell(resultReceiver, LocalServer.ENDED, null);

                int exitValue = 0;
                try {
                    exitValue = process.waitFor();
                } catch (InterruptedException e) {
                    FLog.e(TAG, "onHandleIntent: error waiting for process", e);
                }

                // What rclone wrote goes to the log file. It counts as an
                // error only if rclone ended by itself and reports one: a
                // stream that was stopped is no error.
                if (!output.getLog().isEmpty()) {
                    rclone.logOutput(output.getLog(), endedByItself && exitValue != 0);
                }
            }
        } finally {
            LocalServer.tell(resultReceiver, LocalServer.ENDED, null);
            stopForeground(true);
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        synchronized (this) {
            stopped = true;
            // First the stream is reported as over, then rclone is stopped
            // and its port is free for others.
            LocalServer.tell(resultReceiver, LocalServer.ENDED, null);
            if (null != runningProcess) {
                runningProcess.destroy();
            }
        }
    }

    private void setNotificationChannel() {
        NotificationUtils.createNotificationChannel(this,
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW,
                getString(R.string.streaming_service_notification_channel_description)
        );
    }
}
