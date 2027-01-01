package ca.pkay.rcloneexplorer.Services;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public class LocalServerTest {

    private static final String SECRET = "q2D_x-7Hn0AbCdEfGhIjKl";
    private static final String DATE = "2027/01/01 12:00:00 ";

    private static LocalServer.Output output(String text) {
        return new LocalServer.Output(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), SECRET);
    }

    // The error output of a process fails like this once destroy() has
    // closed it.
    private static LocalServer.Output outputThatFailsAfter(String text) {
        final byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        return new LocalServer.Output(new InputStream() {
            private int next;

            @Override
            public int read() throws IOException {
                if (next < bytes.length) {
                    return bytes[next++] & 0xff;
                }
                throw new IOException("Stream closed");
            }
        }, SECRET);
    }

    private static String repeat(char c, int count) {
        StringBuilder text = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            text.append(c);
        }
        return text.toString();
    }

    // The start line as rclone 1.76.1 writes it, for one file that is played.
    @Test
    public void readsThePortOfAStream() {
        LocalServer.Output output = output(DATE + "NOTICE: Local file system at /storage/emulated/0/Music: "
                + "HTTP Server started on [http://127.0.0.1:43210/" + SECRET + "/]\n");
        assertEquals(43210, output.readPort());
    }

    // For thumbnails the hidden path goes on with the name of the remote.
    @Test
    public void readsThePortOfTheThumbnailServer() {
        LocalServer.Output output = output(DATE + "NOTICE: smb://user@host:445/share: "
                + "HTTP Server started on [http://127.0.0.1:5/" + SECRET + "/my nas/]\n");
        assertEquals(5, output.readPort());
    }

    @Test
    public void readsAStartLineWithoutALineEnd() {
        LocalServer.Output output = output("HTTP Server started on [http://127.0.0.1:65535/" + SECRET + "/]");
        assertEquals(65535, output.readPort());
    }

    @Test
    public void keepsNoLineWithTheSecret() {
        LocalServer.Output output = output(
                DATE + "NOTICE: first\n"
                + DATE + "NOTICE: remote: HTTP Server started on [http://127.0.0.1:43210/" + SECRET + "/]\n"
                + DATE + "ERROR : a.jpg: Failed to open\n"
                + DATE + "ERROR : http://127.0.0.1:43210/" + SECRET + "/a.jpg: something\n"
                + DATE + "ERROR : last");
        assertEquals(43210, output.readPort());
        output.readToEnd();
        assertEquals(DATE + "NOTICE: first\n"
                + DATE + "ERROR : a.jpg: Failed to open\n"
                + DATE + "ERROR : last\n", output.getLog());
    }

    @Test
    public void givesNoPortWhenRcloneEndsFirst() {
        String line = DATE + "CRITICAL: Failed to create file system for \"nas:\": didn't find section in config file";
        LocalServer.Output output = output(line + "\n");
        assertEquals(0, output.readPort());
        output.readToEnd();
        assertEquals(line + "\n", output.getLog());
    }

    @Test
    public void givesNoPortForAnEmptyOutput() {
        LocalServer.Output output = output("");
        assertEquals(0, output.readPort());
        output.readToEnd();
        assertEquals("", output.getLog());
    }

    @Test
    public void takesOnlyAnAddressWithItsOwnSecret() {
        LocalServer.Output output = output(
                "HTTP Server started on [http://127.0.0.1:1111/another-secret/]\n"
                + "HTTP Server started on [http://127.0.0.1:2222/x" + SECRET + "/]\n"
                + "HTTP Server started on [http://127.0.0.1:3333/" + SECRET + "x/]\n"
                + "HTTP Server started on [http://127.0.0.1:4444/a/" + SECRET + "/]\n");
        assertEquals(0, output.readPort());
    }

    @Test
    public void takesOnlyAnAddressOnThisDevice() {
        LocalServer.Output output = output(
                "HTTP Server started on [http://192.168.1.5:1111/" + SECRET + "/]\n"
                + "HTTP Server started on [http://[::1]:2222/" + SECRET + "/]\n"
                + "HTTP Server started on [http://localhost:3333/" + SECRET + "/]\n"
                + "HTTP Server started on [https://127.0.0.1:4444/" + SECRET + "/]\n"
                + "HTTP Server started on [http://127x0x0x1:5555/" + SECRET + "/]\n");
        assertEquals(0, output.readPort());
        output.readToEnd();
        assertEquals("", output.getLog());
    }

    @Test
    public void takesNoPortThatCannotBe() {
        LocalServer.Output output = output(
                "HTTP Server started on [http://127.0.0.1:0/" + SECRET + "/]\n"
                + "HTTP Server started on [http://127.0.0.1:65536/" + SECRET + "/]\n"
                + "HTTP Server started on [http://127.0.0.1:123456/" + SECRET + "/]\n"
                + "HTTP Server started on [http://127.0.0.1:/" + SECRET + "/]\n");
        assertEquals(0, output.readPort());
        output.readToEnd();
        assertEquals("", output.getLog());
    }

    @Test
    public void takesTheFirstStartLine() {
        LocalServer.Output output = output(
                "HTTP Server started on [http://127.0.0.1:1111/" + SECRET + "/]\n"
                + "HTTP Server started on [http://127.0.0.1:2222/" + SECRET + "/]\n");
        assertEquals(1111, output.readPort());
    }

    @Test
    public void keepsOnlyTheFirstPartOfALongOutput() {
        StringBuilder text = new StringBuilder();
        String line = "ERROR : 0123456789012345678901234567890123456789012345678901234567890123456789: Failed";
        for (int i = 0; i < 5000; i++) {
            text.append(line).append('\n');
        }
        LocalServer.Output output = output(text.toString());
        assertEquals(0, output.readPort());
        output.readToEnd();
        String log = output.getLog();
        assertTrue(log.startsWith(line + "\n"));
        assertTrue(log.length() >= 64 * 1024);
        assertFalse(log.length() > 64 * 1024 + line.length() + 1);
    }

    @Test
    public void readsThePortAfterAVeryLongLine() {
        LocalServer.Output output = output(
                "ERROR : " + repeat('x', 5 * LocalServer.Output.LINE_CHARS) + "\n"
                + "HTTP Server started on [http://127.0.0.1:43210/" + SECRET + "/]\n"
                + "ERROR : after\n");
        assertEquals(43210, output.readPort());
        output.readToEnd();
        assertEquals("ERROR : after\n", output.getLog());
    }

    @Test
    public void readsThePortAtTheStartOfAVeryLongLine() {
        LocalServer.Output output = output(
                "HTTP Server started on [http://127.0.0.1:43210/" + SECRET + "/] "
                + repeat('x', 2 * LocalServer.Output.LINE_CHARS) + "\n");
        assertEquals(43210, output.readPort());
    }

    @Test
    public void keepsALineOfTheLongestLength() {
        String longest = repeat('a', LocalServer.Output.LINE_CHARS);
        LocalServer.Output output = output(longest + "\n");
        assertEquals(0, output.readPort());
        output.readToEnd();
        assertEquals(longest + "\n", output.getLog());
    }

    @Test
    public void keepsNoLineThatIsOneLonger() {
        String longest = repeat('a', LocalServer.Output.LINE_CHARS);
        LocalServer.Output output = output(longest + "b\n" + "ERROR : after\n");
        assertEquals(0, output.readPort());
        output.readToEnd();
        assertEquals("ERROR : after\n", output.getLog());
    }

    // The cut goes through the secret: the first part of the line ends
    // with the first half of it.
    @Test
    public void keepsNoPartOfALongLineWithTheSecret() {
        String half = SECRET.substring(0, SECRET.length() / 2);
        String start = repeat('x', LocalServer.Output.LINE_CHARS - half.length());
        LocalServer.Output output = output(
                start + SECRET + " and more\n"
                + "ERROR : after\n");
        assertEquals(0, output.readPort());
        output.readToEnd();
        assertEquals("ERROR : after\n", output.getLog());
        assertFalse(output.getLog().contains(half));
    }

    @Test
    public void readsLinesThatEndWithACarriageReturn() {
        LocalServer.Output output = output(
                "ERROR : one\r\n"
                + "HTTP Server started on [http://127.0.0.1:43210/" + SECRET + "/]\r\n"
                + "ERROR : two\r\n");
        assertEquals(43210, output.readPort());
        output.readToEnd();
        assertEquals("ERROR : one\nERROR : two\n", output.getLog());
    }

    @Test
    public void takesAReadThatFailsForTheEnd() {
        LocalServer.Output output = outputThatFailsAfter("ERROR : one\nERROR : tw");
        assertEquals(0, output.readPort());
        output.readToEnd();
        assertEquals("ERROR : one\n", output.getLog());
    }

    @Test
    public void readsThePortBeforeAReadThatFails() {
        LocalServer.Output output = outputThatFailsAfter(
                "HTTP Server started on [http://127.0.0.1:43210/" + SECRET + "/]\nERROR : one\n");
        assertEquals(43210, output.readPort());
        output.readToEnd();
        assertEquals("ERROR : one\n", output.getLog());
    }

    @Test(expected = IllegalArgumentException.class)
    public void refusesAnEmptySecret() {
        new LocalServer.Output(new ByteArrayInputStream(new byte[0]), "");
    }
}
