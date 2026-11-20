package dev.xcrafttm.xcframe.paper.media;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Locale;

/**
 * Downloads media from player-supplied URLs without letting players probe the server's network: only http/https,
 * public addresses only (checked again after every redirect), at most N redirects, a timeout and a byte cap that is
 * enforced while streaming.
 *
 * <p>Known gap: the JDK client resolves the host again when connecting, so a DNS record that changes between our
 * check and the connect (DNS rebinding) is not caught. Restricting {@code url.allowed-domains} closes it.
 */
public final class UrlFetcher {

    private final HttpClient client;
    private final List<String> allowedDomains;
    private final int maxRedirects;
    private final Duration timeout;
    private final String userAgent;

    public UrlFetcher(List<String> allowedDomains, int maxRedirects, int timeoutSeconds, String version) {
        this.allowedDomains = allowedDomains;
        this.maxRedirects = maxRedirects;
        this.timeout = Duration.ofSeconds(timeoutSeconds);
        this.userAgent = "XCFrame/" + version;
        this.client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(timeout)
                .build();
    }

    public static boolean looksLikeUrl(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        return lower.startsWith("http://") || lower.startsWith("https://");
    }

    /** Fetches the body, throwing {@link IOException} with a player-readable message on any problem. */
    public byte[] fetch(String url, long maxBytes) throws IOException {
        URI uri = parse(url);
        for (int hop = 0; ; hop++) {
            check(uri);
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(timeout)
                    .header("User-Agent", userAgent)
                    .header("Accept", "image/*")
                    .GET()
                    .build();
            HttpResponse<InputStream> response;
            try {
                response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Download interrupted");
            }
            int status = response.statusCode();
            if (status >= 300 && status < 400) {
                response.body().close();
                if (hop >= maxRedirects) {
                    throw new IOException("Too many redirects");
                }
                String location = response.headers().firstValue("Location")
                        .orElseThrow(() -> new IOException("Redirect without target"));
                uri = uri.resolve(parse(location));
                continue;
            }
            if (status != 200) {
                response.body().close();
                throw new IOException("Server answered " + status);
            }
            long announced = response.headers().firstValueAsLong("Content-Length").orElse(-1);
            if (announced > maxBytes) {
                response.body().close();
                throw new IOException("File is larger than " + (maxBytes / 1024 / 1024) + " MiB");
            }
            return readLimited(response.body(), maxBytes);
        }
    }

    private static byte[] readLimited(InputStream body, long maxBytes) throws IOException {
        try (InputStream in = body) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[65536];
            long total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > maxBytes) {
                    throw new IOException("File is larger than " + (maxBytes / 1024 / 1024) + " MiB");
                }
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }

    private static URI parse(String url) throws IOException {
        try {
            return new URI(url.trim());
        } catch (URISyntaxException e) {
            throw new IOException("Not a valid URL");
        }
    }

    private void check(URI uri) throws IOException {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new IOException("Only http and https links are allowed");
        }
        String host = uri.getHost();
        if (host == null || host.isEmpty()) {
            throw new IOException("Link has no host");
        }
        host = host.toLowerCase(Locale.ROOT);
        if (!allowedDomains.isEmpty() && allowedDomains.stream()
                .noneMatch(domain -> hostMatches(uri.getHost().toLowerCase(Locale.ROOT), domain))) {
            throw new IOException("Links from " + host + " are not allowed on this server");
        }
        InetAddress[] addresses;
        try {
            addresses = InetAddress.getAllByName(host);
        } catch (UnknownHostException e) {
            throw new IOException("Unknown host " + host);
        }
        for (InetAddress address : addresses) {
            if (!isPublic(address)) {
                throw new IOException("Links to local or private addresses are not allowed");
            }
        }
    }

    static boolean hostMatches(String host, String domain) {
        return host.equals(domain) || host.endsWith("." + domain);
    }

    /** True for globally routable unicast addresses only. */
    static boolean isPublic(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        byte[] b = address.getAddress();
        if (address instanceof Inet4Address) {
            int first = b[0] & 0xFF;
            int second = b[1] & 0xFF;
            return !(first == 0
                    || (first == 100 && second >= 64 && second <= 127) // carrier-grade NAT
                    || (first == 192 && second == 0 && (b[2] & 0xFF) == 0) // IETF protocol assignments
                    || (first == 198 && (second == 18 || second == 19)) // benchmarking
                    || first >= 240); // reserved and broadcast
        }
        if (address instanceof Inet6Address) {
            int first = b[0] & 0xFF;
            if ((first & 0xFE) == 0xFC) {
                return false; // unique local fc00::/7
            }
            boolean mapped = true;
            for (int i = 0; i < 10; i++) {
                mapped &= b[i] == 0;
            }
            if (mapped && (b[10] & 0xFF) == 0xFF && (b[11] & 0xFF) == 0xFF) {
                try {
                    return isPublic(InetAddress.getByAddress(new byte[]{b[12], b[13], b[14], b[15]}));
                } catch (UnknownHostException e) {
                    return false;
                }
            }
        }
        return true;
    }
}
