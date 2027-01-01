package ca.pkay.rcloneexplorer.util;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * The copies of files that the app makes for its own work. They lie in the
 * app's own storage, which other apps cannot read:
 * <ul>
 * <li>"opened" in the cache: a file of a remote that another app is asked to
 * show. The file provider hands out files of this folder, and of no other
 * folder of the cache.</li>
 * <li>"shared" in the files that Android does not back up: a file that
 * another app shared, until its upload has ended. It is not in the cache,
 * because Android may empty the cache when space is low, and a waiting
 * upload needs its copy. Every share has a folder of its own in there, so
 * that files of the same name from two shares do not meet.</li>
 * </ul>
 * The methods that take a folder in the place of the Context are there for
 * the tests.
 */
public final class WorkingCopies {

    private static final String OPENED = "opened";
    private static final String SHARED = "shared";

    /**
     * The names of the share folders that were made since the app's process
     * started. A screen that is still open may hold one of them.
     */
    private static final Set<String> SHARES_OF_THIS_PROCESS =
            Collections.synchronizedSet(new HashSet<>());

    private WorkingCopies() {
    }

    /**
     * @return the folder for files that another app is asked to show, or
     * null if it cannot be made
     */
    @Nullable
    public static File openedDir(@NonNull Context context) {
        return openedDir(context.getCacheDir());
    }

    @Nullable
    static File openedDir(@NonNull File cacheDir) {
        File dir = new File(cacheDir, OPENED);
        if (!dir.isDirectory() && !dir.mkdirs()) {
            return null;
        }
        return isEntryOf(cacheDir, dir) ? dir : null;
    }

    /**
     * Deletes the files that another app was asked to show.
     */
    public static void clearOpened(@NonNull Context context) {
        clearOpened(context.getCacheDir());
    }

    static void clearOpened(@NonNull File cacheDir) {
        File dir = new File(cacheDir, OPENED);
        if (isEntryOf(cacheDir, dir)) {
            deleteFilesIn(dir);
        }
    }

    /**
     * @return a new, empty folder for the files of one share, or null if it
     * cannot be made
     */
    @Nullable
    public static File newSharedDir(@NonNull Context context) {
        return newSharedDir(context.getNoBackupFilesDir());
    }

    @Nullable
    static File newSharedDir(@NonNull File filesDir) {
        String name = UUID.randomUUID().toString();
        File dir = new File(new File(filesDir, SHARED), name);
        // The name is noted first: the folder must never be there without it,
        // or removeLeftoverShares could take it for a leftover.
        SHARES_OF_THIS_PROCESS.add(name);
        if (!dir.mkdirs()) {
            SHARES_OF_THIS_PROCESS.remove(name);
            return null;
        }
        if (!isShareDir(filesDir, dir)) {
            dir.delete();
            SHARES_OF_THIS_PROCESS.remove(name);
            return null;
        }
        return dir;
    }

    /**
     * Deletes the copy of a shared file, and the folder of its share once
     * that is empty. Nothing happens to a file that is not such a copy: an
     * upload can also start from a file that the user picked.
     *
     * @param path the file an upload was made from
     * @return whether the path named a copy of a shared file
     */
    public static boolean deleteShared(@NonNull Context context, @Nullable String path) {
        return deleteShared(context.getNoBackupFilesDir(), path);
    }

    static boolean deleteShared(@NonNull File filesDir, @Nullable String path) {
        if (path == null || path.isEmpty()) {
            return false;
        }
        File file = new File(path);
        File shareDir = file.getParentFile();
        if (shareDir == null || !isShareDir(filesDir, shareDir)) {
            return false;
        }
        file.delete();
        // Does nothing, as it should, while the folder holds other files of
        // the share.
        shareDir.delete();
        return true;
    }

    /**
     * Deletes a folder that {@link #newSharedDir} made, with the files in it.
     */
    public static void deleteSharedDir(@NonNull Context context, @Nullable File shareDir) {
        deleteSharedDir(context.getNoBackupFilesDir(), shareDir);
    }

    static void deleteSharedDir(@NonNull File filesDir, @Nullable File shareDir) {
        if (shareDir == null || !isShareDir(filesDir, shareDir)) {
            return;
        }
        deleteFilesIn(shareDir);
        shareDir.delete();
    }

    /**
     * Deletes the share folders that an earlier run of the app left behind,
     * for example because the app was ended while a share was open. The
     * caller has made sure that no upload waits or runs: an upload that an
     * earlier run queued still needs its copy.
     */
    public static void removeLeftoverShares(@NonNull Context context) {
        removeLeftoverShares(context.getNoBackupFilesDir());
    }

    static void removeLeftoverShares(@NonNull File filesDir) {
        File sharedDir = new File(filesDir, SHARED);
        if (!isEntryOf(filesDir, sharedDir)) {
            return;
        }
        File[] entries = sharedDir.listFiles();
        if (entries == null) {
            return;
        }
        for (File entry : entries) {
            if (SHARES_OF_THIS_PROCESS.contains(entry.getName())) {
                continue;
            }
            // An entry is emptied only if it is a folder of its own in here.
            // Of a link, the link alone goes.
            if (isEntryOf(sharedDir, entry)) {
                deleteFilesIn(entry);
            }
            entry.delete();
        }
    }

    /**
     * @return a file of this name in the folder. If the folder already holds
     * one, the name gets a number before its ending, as in "photo (1).jpg",
     * or at its end when it has none, so that two files of the same name in
     * one share both have a copy.
     */
    @NonNull
    public static File freeFile(@NonNull File dir, @NonNull String name) {
        File file = new File(dir, name);
        if (!file.exists()) {
            return file;
        }
        // A dot at the very start belongs to the name, as in ".profile".
        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : name;
        String ending = dot > 0 ? name.substring(dot) : "";
        int number = 1;
        do {
            file = new File(dir, stem + " (" + number + ")" + ending);
            number++;
        } while (file.exists());
        return file;
    }

    /**
     * Whether the name can be used for a file directly inside a folder. A
     * name comes from outside the app, from a listing or from a share, and
     * anything but a plain file name could place the file somewhere else.
     */
    public static boolean isPlainFileName(@Nullable String name) {
        return name != null && !name.isEmpty() && !name.contains("/")
                && !name.equals(".") && !name.equals("..");
    }

    /**
     * Whether the folder is the folder of one share: a folder of its own
     * directly in "shared", which is a folder of its own too.
     */
    private static boolean isShareDir(@NonNull File filesDir, @NonNull File dir) {
        File sharedDir = new File(filesDir, SHARED);
        return isEntryOf(filesDir, sharedDir) && isEntryOf(sharedDir, dir);
    }

    /**
     * Whether the entry is a folder or file of its own directly in the
     * folder, by the real paths of both. A path that only looks like it,
     * with ".." in it, does not count, and neither does a link in the folder
     * that leads to another place.
     */
    private static boolean isEntryOf(@NonNull File dir, @NonNull File entry) {
        try {
            File real = entry.getCanonicalFile();
            return real.equals(new File(dir.getCanonicalFile(), entry.getName()));
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Deletes what lies directly in the folder. The folders of this class
     * hold files only; a folder in there that is not empty would stay.
     */
    private static void deleteFilesIn(@NonNull File dir) {
        File[] entries = dir.listFiles();
        if (entries == null) {
            return;
        }
        for (File entry : entries) {
            entry.delete();
        }
    }
}
