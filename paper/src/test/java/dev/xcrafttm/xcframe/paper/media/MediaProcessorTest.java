package dev.xcrafttm.xcframe.paper.media;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.xcrafttm.xcframe.common.media.DecodedMedia;
import dev.xcrafttm.xcframe.common.media.MediaDecoder;
import dev.xcrafttm.xcframe.common.model.MediaType;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class MediaProcessorTest {

    private static final MediaProcessor.Settings SETTINGS = new MediaProcessor.Settings(
            Set.of("png", "jpeg", "gif"), 4096, 256, 64, 50, 1_000_000);

    private static byte[] png(int w, int h, int argb) throws IOException {
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                image.setRGB(x, y, argb);
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    private static List<int[]> frames(int w, int h, int count, boolean transparentCorner) {
        int[] colors = {0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFF00};
        List<int[]> frames = new java.util.ArrayList<>();
        for (int i = 0; i < count; i++) {
            int[] f = new int[w * h];
            java.util.Arrays.fill(f, colors[i % colors.length]);
            if (transparentCorner) {
                f[0] = 0;
            }
            frames.add(f);
        }
        return frames;
    }

    @Test
    void largeStillIsScaledToMax() throws IOException {
        MediaProcessor.Processed p = MediaProcessor.process(png(1000, 500, 0xFF336699), SETTINGS);
        assertEquals(MediaType.PNG, p.type());
        assertEquals(256, p.width());
        assertEquals(128, p.height());
    }

    @Test
    void opaqueJpegStaysJpeg() throws IOException {
        BufferedImage image = new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "jpeg", out);
        MediaProcessor.Processed p = MediaProcessor.process(out.toByteArray(), SETTINGS);
        assertEquals(MediaType.JPEG, p.type());
    }

    @Test
    void disallowedFormatAndHugeSourceAreRejected() throws IOException {
        MediaProcessor.Settings pngOnly = new MediaProcessor.Settings(Set.of("gif"), 4096, 256, 64, 50, 1_000_000);
        assertThrows(IOException.class, () -> MediaProcessor.process(png(4, 4, -1), pngOnly));
        MediaProcessor.Settings tiny = new MediaProcessor.Settings(Set.of("png"), 100, 256, 64, 50, 1_000_000);
        assertThrows(IOException.class, () -> MediaProcessor.process(png(200, 10, -1), tiny));
        assertThrows(IOException.class, () -> MediaProcessor.process(new byte[]{1, 2, 3}, SETTINGS));
    }

    @Test
    void gifRoundTripKeepsFramesDelaysAndTransparency() throws IOException {
        byte[] gif = GifEncoder.encode(frames(32, 16, 3, true), new int[]{100, 200, 300}, 32, 16);
        DecodedMedia decoded = MediaDecoder.decode(gif, 4096, 100, 10_000_000);
        assertEquals(3, decoded.frames().size());
        assertArrayEquals(new int[]{100, 200, 300}, decoded.delaysMs());
        assertEquals(0, decoded.frames().get(0)[0] >>> 24, "corner stays transparent");
        assertEquals(0xFFFF0000, decoded.frames().get(0)[5]);
        assertEquals(0xFF00FF00, decoded.frames().get(1)[5]);
        assertEquals(0, decoded.frames().get(1)[0] >>> 24, "no leftover from frame 0");
    }

    @Test
    void smallGifIsKeptByteForByte() throws IOException {
        byte[] gif = GifEncoder.encode(frames(32, 16, 2, false), new int[]{100, 100}, 32, 16);
        MediaProcessor.Processed p = MediaProcessor.process(gif, SETTINGS);
        assertEquals(MediaType.GIF, p.type());
        assertArrayEquals(gif, p.data());
        assertEquals(200, p.durationMs());
    }

    @Test
    void largeGifIsScaledToSideAndBudget() throws IOException {
        byte[] gif = GifEncoder.encode(frames(256, 128, 40, false), new int[40], 256, 128);
        MediaProcessor.Settings budget = new MediaProcessor.Settings(Set.of("gif"), 4096, 256, 128, 50, 100_000);
        MediaProcessor.Processed p = MediaProcessor.process(gif, budget);
        assertEquals(40, p.frameCount());
        assertTrue(p.width() <= 128);
        assertTrue((long) p.width() * p.height() * 40 <= 100_000);
        DecodedMedia decoded = MediaDecoder.decode(p.data(), 4096, 100, 10_000_000);
        assertEquals(p.width(), decoded.width());
    }

    @Test
    void gifPreviewDecodesOnlyFirstFrameAndCountsAll() throws IOException {
        byte[] gif = GifEncoder.encode(frames(32, 16, 4, true), new int[]{100, 100, 100, 100}, 32, 16);
        MediaDecoder.Preview preview = MediaDecoder.decodePreview(gif, 4096);
        assertEquals(32, preview.width());
        assertEquals(16, preview.height());
        assertEquals(4, preview.frameCount());
        assertEquals(0, preview.firstFrame()[0] >>> 24);
        assertEquals(0xFFFF0000, preview.firstFrame()[5]);
    }

    @Test
    void webpDecodesToPng() throws IOException {
        // Minimal valid 1x1 lossless WebP (VP8L) carrying one red pixel.
        byte[] webp = java.util.Base64.getDecoder().decode(
                "UklGRh4AAABXRUJQVlA4TBEAAAAvAAAAAAfQ//73v/+BiOh/AAA=");
        MediaProcessor.Settings withWebp = new MediaProcessor.Settings(
                Set.of("png", "jpeg", "gif", "webp"), 4096, 256, 64, 50, 1_000_000);
        MediaProcessor.Processed p = MediaProcessor.process(webp, withWebp);
        assertEquals(MediaType.PNG, p.type());
        assertEquals(1, p.width());
        assertEquals(1, p.height());
    }

    @Test
    void tooManyFramesAreRejected() throws IOException {
        byte[] gif = GifEncoder.encode(frames(8, 8, 60, false), new int[60], 8, 8);
        assertThrows(IOException.class, () -> MediaProcessor.process(gif, SETTINGS));
    }

    @Test
    void privateAddressesAreBlocked() throws IOException {
        for (String ip : List.of("127.0.0.1", "10.1.2.3", "192.168.0.10", "172.16.5.4", "169.254.1.1", "100.64.0.1",
                "0.0.0.0", "::1", "fd00::1", "fe80::1", "::ffff:127.0.0.1")) {
            assertFalse(UrlFetcher.isPublic(InetAddress.getByName(ip)), ip);
        }
        assertTrue(UrlFetcher.isPublic(InetAddress.getByName("1.1.1.1")));
        assertTrue(UrlFetcher.isPublic(InetAddress.getByName("2606:4700:4700::1111")));
        assertTrue(UrlFetcher.hostMatches("i.imgur.com", "imgur.com"));
        assertFalse(UrlFetcher.hostMatches("evilimgur.com", "imgur.com"));
    }
}
