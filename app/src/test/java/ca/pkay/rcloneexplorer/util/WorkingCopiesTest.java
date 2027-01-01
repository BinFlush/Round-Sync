package ca.pkay.rcloneexplorer.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeNoException;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

/**
 * The copies that the app makes for its own work lie in two folders of its
 * own storage. The tests use temporary folders in the place of the app's
 * cache and of its files.
 */
public class WorkingCopiesTest {

    @Rule
    public TemporaryFolder temporary = new TemporaryFolder();

    private File cacheDir;
    private File filesDir;

    @Before
    public void makeFolders() throws IOException {
        cacheDir = temporary.newFolder("cache");
        filesDir = temporary.newFolder("no_backup");
    }

    private static File file(File dir, String name) throws IOException {
        File file = new File(dir, name);
        assertTrue(file.createNewFile());
        return file;
    }

    private static File dir(File parent, String name) {
        File dir = new File(parent, name);
        assertTrue(dir.mkdirs());
        return dir;
    }

    private static File link(File parent, String name, File target) {
        File link = new File(parent, name);
        try {
            Files.createSymbolicLink(link.toPath(), target.toPath());
        } catch (IOException | UnsupportedOperationException e) {
            // Not every system lets a test make links.
            assumeNoException(e);
        }
        return link;
    }

    @Test
    public void openedFolderLiesInTheCache() {
        File opened = WorkingCopies.openedDir(cacheDir);
        assertNotNull(opened);
        assertTrue(opened.isDirectory());
        assertEquals(new File(cacheDir, "opened"), opened);
        // Asking again gives the same folder.
        assertEquals(opened, WorkingCopies.openedDir(cacheDir));
    }

    @Test
    public void clearingRemovesTheOpenedFiles() throws IOException {
        File opened = WorkingCopies.openedDir(cacheDir);
        File first = file(opened, "a.pdf");
        File second = file(opened, "b.txt");
        File other = file(cacheDir, "other");

        WorkingCopies.clearOpened(cacheDir);

        assertFalse(first.exists());
        assertFalse(second.exists());
        assertTrue(opened.isDirectory());
        assertTrue(other.exists());
    }

    @Test
    public void clearingWithoutTheFolderDoesNothing() {
        WorkingCopies.clearOpened(cacheDir);
        assertFalse(new File(cacheDir, "opened").exists());
    }

    @Test
    public void everyShareGetsAFolderOfItsOwn() {
        File first = WorkingCopies.newSharedDir(filesDir);
        File second = WorkingCopies.newSharedDir(filesDir);
        assertNotNull(first);
        assertNotNull(second);
        assertNotEquals(first, second);
        assertEquals(new File(filesDir, "shared"), first.getParentFile());
        assertEquals(new File(filesDir, "shared"), second.getParentFile());
    }

    @Test
    public void uploadedCopyIsDeletedWithItsEmptyFolder() throws IOException {
        File shareDir = WorkingCopies.newSharedDir(filesDir);
        File copy = file(shareDir, "photo.jpg");

        assertTrue(WorkingCopies.deleteShared(filesDir, copy.getAbsolutePath()));

        assertFalse(copy.exists());
        assertFalse(shareDir.exists());
        assertTrue(new File(filesDir, "shared").isDirectory());
    }

    @Test
    public void folderStaysWhileItHoldsOtherFilesOfTheShare() throws IOException {
        File shareDir = WorkingCopies.newSharedDir(filesDir);
        File first = file(shareDir, "a.jpg");
        File second = file(shareDir, "b.jpg");

        assertTrue(WorkingCopies.deleteShared(filesDir, first.getAbsolutePath()));
        assertFalse(first.exists());
        assertTrue(second.exists());

        assertTrue(WorkingCopies.deleteShared(filesDir, second.getAbsolutePath()));
        assertFalse(shareDir.exists());
    }

    @Test
    public void fileThatIsNoCopyIsLeftAlone() throws IOException {
        // An upload can start from a file that the user picked.
        File picked = file(dir(temporary.getRoot(), "storage"), "picked.jpg");
        assertFalse(WorkingCopies.deleteShared(filesDir, picked.getAbsolutePath()));
        assertTrue(picked.exists());

        // Neither a file that another app was asked to show,
        File opened = file(WorkingCopies.openedDir(cacheDir), "a.pdf");
        assertFalse(WorkingCopies.deleteShared(filesDir, opened.getAbsolutePath()));
        assertTrue(opened.exists());

        // nor one that lies beside the share folders, or deeper in one.
        File beside = file(dir(filesDir, "shared"), "loose");
        assertFalse(WorkingCopies.deleteShared(filesDir, beside.getAbsolutePath()));
        assertTrue(beside.exists());
        File deeper = file(dir(WorkingCopies.newSharedDir(filesDir), "sub"), "deep");
        assertFalse(WorkingCopies.deleteShared(filesDir, deeper.getAbsolutePath()));
        assertTrue(deeper.exists());
    }

    @Test
    public void pathIsJudgedByWhereItLeadsNotByItsLooks() throws IOException {
        File shareDir = WorkingCopies.newSharedDir(filesDir);
        File other = file(dir(filesDir, "other"), "a.pdf");
        String throughTheShare = shareDir.getAbsolutePath() + "/../../other/a.pdf";
        assertTrue(new File(throughTheShare).exists());

        assertFalse(WorkingCopies.deleteShared(filesDir, throughTheShare));
        assertTrue(other.exists());

        // A folder whose name only starts like the folder of the shares.
        File lookalike = file(dir(dir(filesDir, "shared-other"), "x"), "photo.jpg");
        assertFalse(WorkingCopies.deleteShared(filesDir, lookalike.getAbsolutePath()));
        assertTrue(lookalike.exists());
    }

    @Test
    public void linkAmongTheShareFoldersLeadsNowhere() throws IOException {
        File storage = dir(temporary.getRoot(), "storage");
        File picked = file(storage, "picked.jpg");
        File link = link(dir(filesDir, "shared"), "link", storage);
        File throughTheLink = new File(link, "picked.jpg");
        assertTrue(throughTheLink.exists());

        assertFalse(WorkingCopies.deleteShared(filesDir, throughTheLink.getAbsolutePath()));
        WorkingCopies.deleteSharedDir(filesDir, link);

        assertTrue(picked.exists());
    }

    @Test
    public void noPathIsNoCopy() {
        assertFalse(WorkingCopies.deleteShared(filesDir, null));
        assertFalse(WorkingCopies.deleteShared(filesDir, ""));
        assertFalse(WorkingCopies.deleteShared(filesDir, "name-without-folder"));
    }

    @Test
    public void shareFolderIsDeletedWithItsFiles() throws IOException {
        File shareDir = WorkingCopies.newSharedDir(filesDir);
        file(shareDir, "a.jpg");
        file(shareDir, "b.jpg");
        File other = WorkingCopies.newSharedDir(filesDir);
        File kept = file(other, "c.jpg");

        WorkingCopies.deleteSharedDir(filesDir, shareDir);

        assertFalse(shareDir.exists());
        assertTrue(kept.exists());
        // Deleting it twice, or none at all, is harmless.
        WorkingCopies.deleteSharedDir(filesDir, shareDir);
        WorkingCopies.deleteSharedDir(filesDir, null);
    }

    @Test
    public void folderThatIsNoShareFolderIsNotDeleted() throws IOException {
        File storage = dir(temporary.getRoot(), "storage");
        File picked = file(storage, "picked.jpg");
        WorkingCopies.deleteSharedDir(filesDir, storage);
        assertTrue(picked.exists());

        File opened = WorkingCopies.openedDir(cacheDir);
        File shown = file(opened, "a.pdf");
        WorkingCopies.deleteSharedDir(filesDir, opened);
        assertTrue(shown.exists());

        // The folder of all shares itself is not one share.
        File shareDir = WorkingCopies.newSharedDir(filesDir);
        File copy = file(shareDir, "a.jpg");
        WorkingCopies.deleteSharedDir(filesDir, new File(filesDir, "shared"));
        assertTrue(copy.exists());
    }

    @Test
    public void leftoversOfAnEarlierRunAreRemoved() throws IOException {
        // A folder that this run did not make.
        File earlier = dir(dir(filesDir, "shared"), "6f1c2a9e-0000-4000-8000-000000000000");
        File leftover = file(earlier, "photo.jpg");
        // A folder of this run: a screen may still hold it.
        File current = WorkingCopies.newSharedDir(filesDir);
        File held = file(current, "video.mp4");
        File opened = file(WorkingCopies.openedDir(cacheDir), "a.pdf");

        WorkingCopies.removeLeftoverShares(filesDir);

        assertFalse(leftover.exists());
        assertFalse(earlier.exists());
        assertTrue(held.exists());
        assertTrue(opened.exists());
    }

    @Test
    public void removingLeftoversDoesNotFollowALink() throws IOException {
        File storage = dir(temporary.getRoot(), "storage");
        File picked = file(storage, "picked.jpg");
        File link = link(dir(filesDir, "shared"), "link", storage);

        WorkingCopies.removeLeftoverShares(filesDir);

        // The link is gone. What it led to is untouched.
        assertFalse(Files.isSymbolicLink(link.toPath()));
        assertTrue(picked.exists());
    }

    @Test
    public void linkToAnotherShareFolderIsNotEmptied() throws IOException {
        File current = WorkingCopies.newSharedDir(filesDir);
        File held = file(current, "video.mp4");
        File link = link(new File(filesDir, "shared"), "link", current);

        WorkingCopies.removeLeftoverShares(filesDir);

        assertFalse(Files.isSymbolicLink(link.toPath()));
        assertTrue(held.exists());
    }

    @Test
    public void folderOfTheSharesThatIsALinkIsLeftAlone() throws IOException {
        File storage = dir(temporary.getRoot(), "storage");
        File picked = file(storage, "picked.jpg");
        File inFolder = file(dir(storage, "folder"), "other.jpg");
        link(filesDir, "shared", storage);

        WorkingCopies.removeLeftoverShares(filesDir);
        assertFalse(WorkingCopies.deleteShared(filesDir, new File(filesDir, "shared/folder/other.jpg").getPath()));
        WorkingCopies.deleteSharedDir(filesDir, new File(filesDir, "shared/folder"));

        assertTrue(picked.exists());
        assertTrue(inFolder.exists());
        // No share is started in such a place either.
        assertNull(WorkingCopies.newSharedDir(filesDir));
        assertEquals(2, storage.list().length);
    }

    @Test
    public void openedFolderThatIsALinkIsNotUsed() throws IOException {
        File storage = dir(temporary.getRoot(), "storage");
        File picked = file(storage, "picked.jpg");
        link(cacheDir, "opened", storage);

        assertNull(WorkingCopies.openedDir(cacheDir));
        WorkingCopies.clearOpened(cacheDir);

        assertTrue(picked.exists());
    }

    @Test
    public void removingLeftoversWithoutTheFolderDoesNothing() {
        WorkingCopies.removeLeftoverShares(filesDir);
        assertFalse(new File(filesDir, "shared").exists());
    }

    @Test
    public void nameThatIsFreeIsKept() {
        File shareDir = WorkingCopies.newSharedDir(filesDir);
        assertEquals(new File(shareDir, "photo.jpg"), WorkingCopies.freeFile(shareDir, "photo.jpg"));
    }

    @Test
    public void secondFileOfANameGetsANumber() throws IOException {
        File shareDir = WorkingCopies.newSharedDir(filesDir);
        file(shareDir, "photo.jpg");

        File second = WorkingCopies.freeFile(shareDir, "photo.jpg");
        assertEquals(new File(shareDir, "photo (1).jpg"), second);
        assertTrue(second.createNewFile());

        assertEquals(new File(shareDir, "photo (2).jpg"), WorkingCopies.freeFile(shareDir, "photo.jpg"));
        // A name that is still free is not changed by its neighbours.
        assertEquals(new File(shareDir, "other.jpg"), WorkingCopies.freeFile(shareDir, "other.jpg"));
    }

    @Test
    public void numberStandsBeforeTheEnding() throws IOException {
        File shareDir = WorkingCopies.newSharedDir(filesDir);
        file(shareDir, "archive.tar.gz");
        file(shareDir, "notes");
        file(shareDir, ".profile");

        assertEquals(new File(shareDir, "archive.tar (1).gz"), WorkingCopies.freeFile(shareDir, "archive.tar.gz"));
        // A name without an ending gets the number at its end.
        assertEquals(new File(shareDir, "notes (1)"), WorkingCopies.freeFile(shareDir, "notes"));
        assertEquals(new File(shareDir, ".profile (1)"), WorkingCopies.freeFile(shareDir, ".profile"));
    }

    @Test
    public void numberedNameStaysInTheFolder() throws IOException {
        File shareDir = WorkingCopies.newSharedDir(filesDir);
        // Names of dots are plain file names too.
        for (String name : new String[]{"a.jpg", "...", "a.", ".a.", " "}) {
            file(shareDir, name);

            File second = WorkingCopies.freeFile(shareDir, name);

            assertNotEquals(new File(shareDir, name), second);
            assertEquals(shareDir, second.getParentFile());
            assertTrue(WorkingCopies.isPlainFileName(second.getName()));
            assertFalse(second.exists());
        }
    }

    @Test
    public void plainFileNames() {
        assertTrue(WorkingCopies.isPlainFileName("photo.jpg"));
        assertTrue(WorkingCopies.isPlainFileName(".hidden"));
        assertTrue(WorkingCopies.isPlainFileName("a..b"));
        assertTrue(WorkingCopies.isPlainFileName("name with spaces"));
    }

    @Test
    public void namesThatCouldLeadSomewhereElse() {
        assertFalse(WorkingCopies.isPlainFileName(null));
        assertFalse(WorkingCopies.isPlainFileName(""));
        assertFalse(WorkingCopies.isPlainFileName("."));
        assertFalse(WorkingCopies.isPlainFileName(".."));
        assertFalse(WorkingCopies.isPlainFileName("../files/rclone.conf"));
        assertFalse(WorkingCopies.isPlainFileName("folder/name"));
        assertFalse(WorkingCopies.isPlainFileName("/name"));
    }
}
