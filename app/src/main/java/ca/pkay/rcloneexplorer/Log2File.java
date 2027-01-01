package ca.pkay.rcloneexplorer;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.AsyncTask;

import androidx.annotation.NonNull;

import ca.pkay.rcloneexplorer.util.FLog;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;

public class Log2File {

    private static final String TAG = "Log2File";
    // The log file starts anew when it has grown past this size.
    private static final long MAX_LOG_BYTES = 10L * 1024 * 1024;
    private Context context;

    public Log2File(Context context) {
        this.context = context;
    }

    /**
     * The log file. It lies in the app's own storage, which other apps
     * cannot read. The logging settings can pass it on to another app; the
     * file provider hands out files of this folder for that.
     */
    @NonNull
    public static File logFile(@NonNull Context context) {
        return new File(new File(context.getFilesDir(), "logs"), "log.txt");
    }

    public void log(String message) {
        File logFile = logFile(context);

        clearLogsIfTooBif(logFile);

        @SuppressLint("SimpleDateFormat")
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        String currentDateTime = dateFormat.format(new Date());

        String logMessage = currentDateTime + " - " + message + "\n";

        new WriteToFile(logFile, logMessage).execute();
    }

    private void clearLogsIfTooBif(File logFile) {
        if (logFile.length() > MAX_LOG_BYTES) {
            logFile.delete();
        }
    }

    private static class WriteToFile extends AsyncTask<Void, Void, Void> {

        private File logFile;
        private String logMessage;

        WriteToFile(File logFile, String logMessage) {
            this.logFile = logFile;
            this.logMessage = logMessage;
        }
        @Override
        protected Void doInBackground(Void... voids) {
            try {
                File folder = logFile.getParentFile();
                if (folder != null) {
                    folder.mkdirs();
                }
                FileOutputStream stream = new FileOutputStream(logFile, true);
                stream.write(logMessage.getBytes());
                stream.close();
            } catch (IOException e) {
                FLog.e(TAG, "Could not write log file", e);
            }
            return null;
        }
    }
}
