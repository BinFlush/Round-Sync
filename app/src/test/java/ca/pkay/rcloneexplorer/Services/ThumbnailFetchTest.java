package ca.pkay.rcloneexplorer.Services;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.After;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class ThumbnailFetchTest {

    private static final String SECRET = "q2D_x-7Hn0AbCdEfGhIjKl";
    private static final String REMOTE = "nas";
    private static final String PATH = "holiday/picture.jpg";

    private static final String OK = "HTTP/1.1 200 OK\r\nContent-Length: 5\r\nConnection: close\r\n\r\nhello";
    private static final String NOT_FOUND = "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n";

    private final List<Closeable> opened = new ArrayList<>();
    private final ProxySelector proxySelectorBefore = ProxySelector.getDefault();

    @After
    public void closeAll() throws IOException {
        ProxySelector.setDefault(proxySelectorBefore);
        for (Closeable closeable : opened) {
            closeable.close();
        }
    }

    /**
     * Stands in for rclone's server: it gives every connection the same
     * answer and notes what was asked for.
     */
    private static final class Server implements Closeable {

        private final ServerSocket socket;
        private final byte[] answer;
        // The connections that get no answer. They are held here so that
        // they stay open until the test has ended.
        private final List<Socket> unanswered = Collections.synchronizedList(new ArrayList<Socket>());
        // The head of every request: its first line and its headers.
        final List<String> requests = Collections.synchronizedList(new ArrayList<String>());

        /**
         * @param answer what is sent to every connection, or null to send
         *               nothing and keep the connection open
         */
        Server(String answer) throws IOException {
            this.socket = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
            this.answer = answer == null ? null : answer.getBytes(StandardCharsets.ISO_8859_1);
            Thread thread = new Thread(this::serve);
            thread.setDaemon(true);
            thread.start();
        }

        int port() {
            return socket.getLocalPort();
        }

        // The address as ThumbnailsLoadingService makes it.
        String address(String remoteName) {
            return LocalServer.address(port(), "/" + SECRET + "/" + remoteName);
        }

        String firstLineOfRequest(int index) {
            return requests.get(index).split("\r\n")[0];
        }

        private void serve() {
            while (!socket.isClosed()) {
                try {
                    Socket connection = socket.accept();
                    connection.setSoTimeout(5000);
                    requests.add(readHead(connection.getInputStream()));
                    if (answer == null) {
                        // Left open: the client waits until its own
                        // time is up.
                        unanswered.add(connection);
                        continue;
                    }
                    OutputStream out = connection.getOutputStream();
                    out.write(answer);
                    out.flush();
                    connection.close();
                } catch (IOException e) {
                    // the test has ended, or the client went away
                }
            }
        }

        private static String readHead(InputStream in) throws IOException {
            ByteArrayOutputStream head = new ByteArrayOutputStream();
            int matched = 0;
            int next;
            while (matched < 4 && (next = in.read()) != -1) {
                head.write(next);
                boolean wanted = (matched % 2 == 0) ? next == '\r' : next == '\n';
                matched = wanted ? matched + 1 : (next == '\r' ? 1 : 0);
            }
            return new String(head.toByteArray(), StandardCharsets.ISO_8859_1);
        }

        @Override
        public void close() throws IOException {
            socket.close();
            synchronized (unanswered) {
                for (Socket connection : unanswered) {
                    connection.close();
                }
            }
        }
    }

    private Server server(String answer) throws IOException {
        Server server = new Server(answer);
        opened.add(server);
        return server;
    }

    private static ThumbnailFetch fetch(final String address, String remoteName, String path) {
        return new ThumbnailFetch(new ThumbnailFetch.Servers() {
            @Override
            public String getAddress(String name) {
                return name.equals(remoteName) ? address : null;
            }
        }, remoteName, path);
    }

    private static String read(InputStream in) throws IOException {
        ByteArrayOutputStream content = new ByteArrayOutputStream();
        byte[] buffer = new byte[64];
        int count;
        while ((count = in.read(buffer)) != -1) {
            content.write(buffer, 0, count);
        }
        return new String(content.toByteArray(), StandardCharsets.ISO_8859_1);
    }

    private static ThumbnailFetch.Failure failureOf(ThumbnailFetch fetch) {
        try {
            fetch.open();
        } catch (ThumbnailFetch.Failure e) {
            return e;
        }
        fail("the fetch did not fail");
        return null;
    }

    // The failure names the kind of the error and nothing else of it.
    private static void assertNotReached(Throwable failure) {
        assertTrue(failure.getMessage(),
                failure.getMessage().matches("the thumbnail server was not reached \\([A-Za-z]+\\)"));
    }

    // What Glide, at its own log level, writes to the system log about a
    // failure: its text and the errors behind it.
    private static void assertNamesNoAddress(Throwable failure, Server server) {
        assertNull(failure.getCause());
        assertEquals(0, failure.getSuppressed().length);
        String text = failure.toString();
        assertFalse(text, text.contains(SECRET));
        assertFalse(text, text.contains("127.0.0.1"));
        assertFalse(text, text.contains(String.valueOf(server.port())));
        assertFalse(text, text.contains(REMOTE));
        assertFalse(text, text.contains("picture"));
    }

    @Test
    public void fetchesAFile() throws IOException {
        Server server = server(OK);
        ThumbnailFetch fetch = fetch(server.address(REMOTE), REMOTE, PATH);

        assertEquals("hello", read(fetch.open()));
        fetch.close();

        assertEquals(1, server.requests.size());
        assertEquals("GET /" + SECRET + "/nas/holiday/picture.jpg HTTP/1.1", server.firstLineOfRequest(0));
    }

    @Test
    public void asksTheServerToCloseTheConnection() throws IOException {
        Server server = server(OK);
        ThumbnailFetch fetch = fetch(server.address(REMOTE), REMOTE, PATH);

        read(fetch.open());
        fetch.close();

        assertTrue(server.requests.get(0), server.requests.get(0).contains("\r\nConnection: close\r\n"));
    }

    // Names that end an address early, or change it, when they are not
    // escaped: the server must be asked for the whole name.
    @Test
    public void asksForANameWithMarksInIt() throws IOException {
        Server server = server(OK);
        ThumbnailFetch fetch = fetch(server.address(REMOTE), REMOTE, "a b/100% #1 (new)?.jpg");

        read(fetch.open());
        fetch.close();

        assertEquals("GET /" + SECRET + "/nas/a%20b/100%25%20%231%20%28new%29%3F.jpg HTTP/1.1",
                server.firstLineOfRequest(0));
    }

    @Test
    public void asksForARemoteWithASpaceInItsName() throws IOException {
        Server server = server(OK);
        ThumbnailFetch fetch = fetch(server.address("my nas"), "my nas", "it's (1).jpg");

        read(fetch.open());
        fetch.close();

        assertEquals("GET /" + SECRET + "/my%20nas/it%27s%20%281%29.jpg HTTP/1.1", server.firstLineOfRequest(0));
    }

    // With a proxy set for the whole system, the server is still asked
    // directly, and nobody is asked for a proxy.
    @Test
    public void asksNoProxy() throws IOException {
        Server server = server(OK);
        final Server proxy = server(NOT_FOUND);
        final AtomicInteger asked = new AtomicInteger();
        ProxySelector.setDefault(new ProxySelector() {
            @Override
            public List<Proxy> select(URI uri) {
                asked.incrementAndGet();
                return Collections.singletonList(
                        new Proxy(Proxy.Type.HTTP, new InetSocketAddress("127.0.0.1", proxy.port())));
            }

            @Override
            public void connectFailed(URI uri, SocketAddress address, IOException e) {
            }
        });
        ThumbnailFetch fetch = fetch(server.address(REMOTE), REMOTE, PATH);

        assertEquals("hello", read(fetch.open()));
        fetch.close();

        assertEquals(0, asked.get());
        assertEquals(0, proxy.requests.size());
        assertEquals(1, server.requests.size());
    }

    @Test
    public void followsNoRedirect() throws IOException {
        Server elsewhere = server(OK);
        Server server = server("HTTP/1.1 302 Found\r\nLocation: http://127.0.0.1:" + elsewhere.port()
                + "/elsewhere\r\nContent-Length: 0\r\nConnection: close\r\n\r\n");
        ThumbnailFetch fetch = fetch(server.address(REMOTE), REMOTE, PATH);

        ThumbnailFetch.Failure failure = failureOf(fetch);

        assertEquals("the thumbnail server answered 302", failure.getMessage());
        assertEquals(1, server.requests.size());
        assertEquals(0, elsewhere.requests.size());
        assertNamesNoAddress(failure, server);
    }

    @Test
    public void countsOnlyTheAnswer200() throws IOException {
        for (String status : new String[]{"206 Partial Content", "404 Not Found", "500 Internal Server Error"}) {
            Server server = server("HTTP/1.1 " + status + "\r\nContent-Length: 5\r\nConnection: close\r\n\r\nhello");
            ThumbnailFetch fetch = fetch(server.address(REMOTE), REMOTE, PATH);

            ThumbnailFetch.Failure failure = failureOf(fetch);

            assertEquals("the thumbnail server answered " + status.substring(0, 3), failure.getMessage());
            assertNamesNoAddress(failure, server);
        }
    }

    @Test
    public void failsWhileNoServerRuns() {
        ThumbnailFetch fetch = fetch(null, REMOTE, PATH);

        ThumbnailFetch.Failure failure = failureOf(fetch);

        assertTrue(Thumbnail.foundNoServer(failure));
        assertFalse(Thumbnail.foundNoServer(new IOException("another error")));
    }

    @Test
    public void namesNoAddressWhenNothingListens() throws IOException {
        Server server = server(OK);
        String address = server.address(REMOTE);
        server.close();
        ThumbnailFetch fetch = fetch(address, REMOTE, PATH);

        ThumbnailFetch.Failure failure = failureOf(fetch);

        assertFalse(Thumbnail.foundNoServer(failure));
        assertNotReached(failure);
        assertNamesNoAddress(failure, server);
    }

    @Test
    public void namesNoAddressWhenTheAnswerIsNotHttp() throws IOException {
        Server server = server("not an answer of a web server\r\n\r\n");
        ThumbnailFetch fetch = fetch(server.address(REMOTE), REMOTE, PATH);

        ThumbnailFetch.Failure failure = failureOf(fetch);

        // The JDK's connection gives the status -1 for such an answer.
        assertEquals("the thumbnail server answered -1", failure.getMessage());
        assertNamesNoAddress(failure, server);
    }

    // rclone has ended while the fetch was under way: whoever answered,
    // the answer does not count.
    @Test
    public void dropsTheAnswerWhenTheServerHasEnded() throws IOException {
        final Server server = server(OK);
        final AtomicInteger asked = new AtomicInteger();
        ThumbnailFetch fetch = new ThumbnailFetch(new ThumbnailFetch.Servers() {
            @Override
            public String getAddress(String name) {
                return asked.getAndIncrement() == 0 ? server.address(REMOTE) : null;
            }
        }, REMOTE, PATH);

        ThumbnailFetch.Failure failure = failureOf(fetch);

        assertEquals("the thumbnail server has ended", failure.getMessage());
        assertEquals(1, server.requests.size());
        assertNamesNoAddress(failure, server);
    }

    // A later start of the server has another secret, also when the
    // system gives it the same port.
    @Test
    public void dropsTheAnswerWhenAnotherServerRunsByNow() throws IOException {
        final Server server = server(OK);
        final AtomicInteger asked = new AtomicInteger();
        ThumbnailFetch fetch = new ThumbnailFetch(new ThumbnailFetch.Servers() {
            @Override
            public String getAddress(String name) {
                return asked.getAndIncrement() == 0
                        ? server.address(REMOTE) : "http://127.0.0.1:" + server.port() + "/anotherSecret/nas";
            }
        }, REMOTE, PATH);

        assertEquals("the thumbnail server has ended", failureOf(fetch).getMessage());
    }

    // The answer announces a piece of 100 bytes and ends after five.
    @Test
    public void namesNoAddressWhenTheContentBreaksOff() throws IOException {
        Server server = server("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\nConnection: close\r\n\r\n"
                + "64\r\nhello");
        ThumbnailFetch fetch = fetch(server.address(REMOTE), REMOTE, PATH);
        InputStream content = fetch.open();

        try {
            read(content);
            fail("the read did not fail");
        } catch (ThumbnailFetch.Failure failure) {
            assertNotReached(failure);
            assertNamesNoAddress(failure, server);
        } finally {
            fetch.close();
        }
    }

    @Test
    public void givesUpWhenTheServerDoesNotAnswer() throws IOException {
        Server server = server(null);
        ThumbnailFetch fetch = fetch(server.address(REMOTE), REMOTE, PATH);

        long start = System.nanoTime();
        ThumbnailFetch.Failure failure = failureOf(fetch);
        long milliseconds = (System.nanoTime() - start) / 1000000;

        assertEquals("the thumbnail server was not reached (SocketTimeoutException)", failure.getMessage());
        assertTrue("gave up after " + milliseconds + " ms", milliseconds >= 2000 && milliseconds < 10000);
        assertNamesNoAddress(failure, server);
    }

    @Test
    public void doesNotAskOnceItIsNotWanted() throws IOException {
        Server server = server(OK);
        ThumbnailFetch fetch = fetch(server.address(REMOTE), REMOTE, PATH);

        fetch.cancel();
        ThumbnailFetch.Failure failure = failureOf(fetch);

        assertEquals("the thumbnail is not wanted any more", failure.getMessage());
        assertEquals(0, server.requests.size());
    }

    @Test
    public void canBeClosedTwiceAndBeforeItIsOpened() throws IOException {
        Server server = server(OK);
        ThumbnailFetch fetch = fetch(server.address(REMOTE), REMOTE, PATH);

        fetch.close();
        read(fetch.open());
        fetch.close();
        fetch.close();
    }
}
