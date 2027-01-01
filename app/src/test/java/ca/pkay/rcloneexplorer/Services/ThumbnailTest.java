package ca.pkay.rcloneexplorer.Services;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

public class ThumbnailTest {

    // The name under which Glide stores the picture on the device.
    private static byte[] storedName(Thumbnail thumbnail) throws NoSuchAlgorithmException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        thumbnail.updateDiskCacheKey(digest);
        return digest.digest();
    }

    @Test
    public void sameRemoteAndPathIsTheSameThumbnail() throws NoSuchAlgorithmException {
        Thumbnail first = new Thumbnail("nas", "holiday/picture.jpg");
        Thumbnail second = new Thumbnail("nas", "holiday/picture.jpg");

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
        assertArrayEquals(storedName(first), storedName(second));
    }

    @Test
    public void anotherRemoteOrPathIsAnotherThumbnail() throws NoSuchAlgorithmException {
        Thumbnail thumbnail = new Thumbnail("nas", "holiday/picture.jpg");
        Thumbnail otherRemote = new Thumbnail("cloud", "holiday/picture.jpg");
        Thumbnail otherPath = new Thumbnail("nas", "holiday/picture2.jpg");

        assertNotEquals(thumbnail, otherRemote);
        assertNotEquals(thumbnail, otherPath);
        assertFalse(Arrays.equals(storedName(thumbnail), storedName(otherRemote)));
        assertFalse(Arrays.equals(storedName(thumbnail), storedName(otherPath)));
    }

    // The same letters, cut in another place.
    @Test
    public void remoteAndPathAreNotMixedUp() throws NoSuchAlgorithmException {
        Thumbnail first = new Thumbnail("nas", "2/picture.jpg");
        Thumbnail second = new Thumbnail("nas2", "/picture.jpg");

        assertNotEquals(first, second);
        assertFalse(Arrays.equals(storedName(first), storedName(second)));

        Thumbnail third = new Thumbnail("a\u0000b", "c");
        Thumbnail fourth = new Thumbnail("a", "b\u0000c");

        assertNotEquals(third, fourth);
        assertFalse(Arrays.equals(storedName(third), storedName(fourth)));
    }

    // At its own log level, Glide writes this text to the system log when
    // a load fails.
    @Test
    public void itsTextNamesNeitherTheRemoteNorTheFile() {
        String text = new Thumbnail("nas", "holiday/picture.jpg").toString();

        assertFalse(text, text.contains("nas"));
        assertFalse(text, text.contains("holiday"));
        assertFalse(text, text.contains("picture"));
    }
}
