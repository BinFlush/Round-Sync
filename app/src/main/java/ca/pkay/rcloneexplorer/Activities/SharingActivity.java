package ca.pkay.rcloneexplorer.Activities;

import static ca.pkay.rcloneexplorer.util.ActivityHelper.tryStartService;

import android.annotation.SuppressLint;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.AsyncTask;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import ca.pkay.rcloneexplorer.Dialogs.Dialogs;
import ca.pkay.rcloneexplorer.Dialogs.LoadingDialog;
import ca.pkay.rcloneexplorer.Fragments.ShareFragment;
import ca.pkay.rcloneexplorer.Fragments.ShareRemotesFragment;
import ca.pkay.rcloneexplorer.Items.RemoteItem;
import ca.pkay.rcloneexplorer.R;
import ca.pkay.rcloneexplorer.Rclone;
import ca.pkay.rcloneexplorer.RuntimeConfiguration;
import ca.pkay.rcloneexplorer.util.ActivityHelper;
import ca.pkay.rcloneexplorer.util.FLog;
import ca.pkay.rcloneexplorer.util.WorkingCopies;
import ca.pkay.rcloneexplorer.workmanager.EphemeralTaskManager;
import es.dmoral.toasty.Toasty;

public class SharingActivity extends AppCompatActivity implements ShareRemotesFragment.OnRemoteClickListener,
        ShareFragment.OnShareDestinationSelected {

    private static final String TAG = "SharingActivity";
    private Fragment fragment;
    private ArrayList<String> uploadList;
    private boolean isDataReady;
    // The copies of what was shared, in a folder of this screen's own.
    private File copyDir;
    private CopyFile copyTask;
    // Whether the copies are queued for upload, or will be when the copying
    // has ended. From then on the upload removes them.
    private boolean destinationChosen;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(RuntimeConfiguration.attach(this, newBase));
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        // Other apps start this screen, with what they want to share.
        ActivityHelper.dropUnreadableExtras(getIntent());
        super.onCreate(savedInstanceState);
        ActivityHelper.applyTheme(this);
        setContentView(R.layout.activity_sharing);
        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        Rclone rclone = new Rclone(this);
        uploadList = new ArrayList<>();
        EphemeralTaskManager.Companion.removeLeftoverShares(this);

        Intent intent = getIntent();
        String action = intent.getAction();
        String type = intent.getType();

        if (Intent.ACTION_SEND.equals(action) && type != null) {
            copyFiles(sharedUris(intent, false));
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(action) && type != null) {
            copyFiles(sharedUris(intent, true));
        } else {
            finish();
            return;
        }

        if (rclone.isConfigEncrypted() || !rclone.isConfigFileCreated() || rclone.getRemotes().isEmpty()) {
            AlertDialog.Builder builder = new AlertDialog.Builder(this);
            builder
                    .setTitle(R.string.app_not_configured)
                    .setMessage(R.string.open_app_to_configure)
                    .setPositiveButton(R.string.ok, (dialog, which) -> finish())
                    .show();
        } else {
            startRemotesFragment();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (!destinationChosen) {
            // Nothing will be uploaded from this screen, so its copies go.
            if (copyTask != null) {
                copyTask.cancel(false);
            }
            WorkingCopies.deleteSharedDir(this, copyDir);
        }
    }

    @Override
    public void onBackPressed() {
        if (fragment != null && fragment instanceof ShareFragment) {
            if (((ShareFragment)fragment).onBackButtonPressed()) {
                return;
            }
        }
        super.onBackPressed();
    }

    private void startRemotesFragment() {
        fragment = ShareRemotesFragment.newInstance();
        FragmentManager fragmentManager = getSupportFragmentManager();

        for (int i = 0; i < fragmentManager.getBackStackEntryCount(); i++) {
            fragmentManager.popBackStack();
        }

        fragmentManager.beginTransaction().replace(R.id.flFragment, fragment).commit();
    }

    @Override
    public void onRemoteClick(RemoteItem remote) {
        startRemote(remote);
    }

    private void startRemote(RemoteItem remoteItem) {
        fragment = ShareFragment.newInstance(remoteItem);
        FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
        transaction.replace(R.id.flFragment, fragment);
        transaction.addToBackStack(null);
        transaction.commit();
    }

    @Override
    public void onShareDestinationSelected(RemoteItem remote, String path) {
        if (destinationChosen) {
            // A second tap. The copies are uploaded once.
            return;
        }
        destinationChosen = true;
        new UploadTask(this, remote, path).execute();
    }

    private void copyFiles(ArrayList<Uri> uris) {
        isDataReady = false;
        copyDir = WorkingCopies.newSharedDir(this);
        copyTask = new CopyFile(this, uris);
        copyTask.execute();
    }

    /**
     * What came with the share, entry by entry. The sending app fills this
     * in, so the kind of every entry is checked. An entry that is not an
     * address is null here, and the copy refuses it like any address it
     * cannot use.
     *
     * @param several whether a list of addresses is expected, or a single one
     */
    @NonNull
    private static ArrayList<Uri> sharedUris(@NonNull Intent intent, boolean several) {
        Object shared = null;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                // Android 14 and newer check the class before they build the
                // object.
                if (several) {
                    shared = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri.class);
                } else {
                    shared = intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri.class);
                }
            } else {
                Bundle extras = intent.getExtras();
                if (extras != null) {
                    shared = extras.get(Intent.EXTRA_STREAM);
                }
            }
        } catch (RuntimeException e) {
            // Extras that hold something this app cannot unpack.
            FLog.w(TAG, "Can't read what was shared", e);
        }
        if (several) {
            return listOfType(Uri.class, shared);
        }
        ArrayList<Uri> uris = new ArrayList<>();
        uris.add(ofType(Uri.class, shared));
        return uris;
    }

    /**
     * @return the value, or null if it is not of the given type
     */
    @Nullable
    static <T> T ofType(@NonNull Class<T> type, @Nullable Object value) {
        return type.isInstance(value) ? type.cast(value) : null;
    }

    /**
     * @return the entries of the list, with null in the place of every entry
     * that is not of the given type. A value that is no list gives a list
     * with the single entry null.
     */
    @NonNull
    static <T> ArrayList<T> listOfType(@NonNull Class<T> type, @Nullable Object value) {
        ArrayList<T> entries = new ArrayList<>();
        if (value instanceof ArrayList) {
            for (Object entry : (ArrayList<?>) value) {
                entries.add(ofType(type, entry));
            }
        } else {
            entries.add(null);
        }
        return entries;
    }


    @SuppressLint("StaticFieldLeak")
    private class UploadTask extends AsyncTask<Void, Void, Void> {

        RemoteItem remote;
        String path;
        Context context;
        LoadingDialog loadingDialog;

        UploadTask(Context context, RemoteItem remote, String path) {
            this.context = context;
            this.remote = remote;
            this.path = path;
        }

        @Override
        protected void onPreExecute() {
            super.onPreExecute();
            loadingDialog = new LoadingDialog()
                    .setTitle(R.string.loading)
                    .setNegativeButton(R.string.cancel)
                    .setOnNegativeListener(() -> {
                        if (getStatus() == AsyncTask.Status.FINISHED) {
                            // The uploads are queued and keep their copies.
                            return;
                        }
                        // The user stops the wait and can choose again.
                        destinationChosen = false;
                        cancel(true);
                    });
            loadingDialog.show(getSupportFragmentManager(), "loading dialog");
        }

        @Override
        protected Void doInBackground(Void... voids) {
            while (!isDataReady && !isCancelled()) {
                try {
                    Thread.sleep(3000);
                } catch (InterruptedException e) {
                    FLog.e(TAG, "UploadTask/doInBackground: error waiting for data", e);
                }
            }
            return null;
        }

        @Override
        protected void onPostExecute(Void aVoid) {
            super.onPostExecute(aVoid);
            Dialogs.dismissSilently(loadingDialog);

            for (String uploadFile : uploadList) {
                EphemeralTaskManager.Companion.queueUpload(this.context, remote, uploadFile, path);
            }
            finish();
        }
    }

    private boolean isForeignContent(@NonNull Uri uri) {
        String authority = uri.getAuthority();
        if (!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme()) || authority == null) {
            return false;
        }
        // An authority can carry a user id in front, as in "0@authority".
        authority = authority.substring(authority.lastIndexOf('@') + 1);
        ProviderInfo provider = getPackageManager().resolveContentProvider(authority, 0);
        return provider == null || !getPackageName().equals(provider.packageName);
    }

    @SuppressLint("StaticFieldLeak")
    private class CopyFile extends AsyncTask<Void, Void, Boolean> {

        private static final String TAG = "SharingActvty/CopyFile";
        private Context context;
        private ArrayList<Uri> uris;

        CopyFile(Context context, ArrayList<Uri> uris) {
            this.context = context;
            this.uris = uris;
        }

        @Override
        protected Boolean doInBackground(Void... voids) {
            boolean success = true;
            if (copyDir == null) {
                FLog.w(TAG, "Can't make a folder for the copies");
                return false;
            }
            for (Uri uri : uris) {
                if (isCancelled()) {
                    return false;
                }
                String fileName;
                if (null == uri || null == uri.getScheme() || null == uri.getPath()) {
                    FLog.w(TAG, "Can't copy invalid uri %s", uri);
                    success = false;
                    continue;
                }
                // Only take what another app offers through its content provider. A file
                // address, or one of this app's own providers, is opened with this app's
                // own rights and can name files that the sending app may not read.
                if (!isForeignContent(uri)) {
                    FLog.w(TAG, "Can't copy uri that is not another app's content %s", uri);
                    success = false;
                    continue;
                }

                // The sending app answers the next two questions, the name and
                // the content, and what it throws in doing so arrives here.
                try {
                    fileName = resolveName(uri);
                } catch (Exception e) {
                    FLog.w(TAG, "Can't get the name of %s", e, uri);
                    success = false;
                    continue;
                }
                // The name comes with the share. Anything but a plain file name
                // could place the copy outside of its folder.
                if (!WorkingCopies.isPlainFileName(fileName)) {
                    FLog.w(TAG, "Can't copy file with invalid name %s", fileName);
                    success = false;
                    continue;
                }
                // A second file of the same name gets a number in its name.
                File outFile = WorkingCopies.freeFile(copyDir, fileName);
                boolean copied = false;
                try (InputStream in = getContentResolver().openInputStream(uri);
                     FileOutputStream out = new FileOutputStream(outFile)) {
                    if (null != in) {
                        byte[] buf = new byte[4096];
                        int len;
                        while (!isCancelled() && (len = in.read(buf)) > 0) {
                            out.write(buf, 0, len);
                        }
                        out.flush();
                        copied = !isCancelled();
                    }
                } catch (Exception e) {
                    FLog.e(TAG, "Copy error: ", e);
                    copied = false;
                }
                if (copied) {
                    uploadList.add(outFile.getAbsolutePath());
                } else {
                    // A copy that was not read to the end is not uploaded.
                    outFile.delete();
                    success = false;
                }
            }
            return success;
        }

        @NonNull
        private String resolveName(@NonNull Uri uri) {
            String[] projection = {OpenableColumns.DISPLAY_NAME};
            try (Cursor cursor = getContentResolver().query(uri, projection, null, null, null)) {
                if (null != cursor && cursor.moveToFirst()) {
                    int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if(index>=0) {
                        String name = cursor.getString(index);
                        if (null != name) {
                            return name;
                        }
                    }
                }
            }
            List<String> segments = uri.getPathSegments();
            if (segments.size() >= 1) {
                return segments.get(segments.size() - 1);
            }
            return "unnamed";
        }

        @Override
        protected void onPostExecute(Boolean success) {
            super.onPostExecute(success);
            if (!success) {
                Toasty.error(context, getString(R.string.error_retrieving_files), Toast.LENGTH_LONG, true).show();
                finish();
            }
            isDataReady = true;
        }

        @Override
        protected void onCancelled() {
            super.onCancelled();
            // The screen is gone. This removes a file that was still being
            // written when the screen deleted the folder.
            WorkingCopies.deleteSharedDir(SharingActivity.this, copyDir);
        }
    }
}
