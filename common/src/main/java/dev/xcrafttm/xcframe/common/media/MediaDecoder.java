package dev.xcrafttm.xcframe.common.media;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageInputStream;
import org.w3c.dom.Node;

/**
 * Size-limited decoding of PNG, JPEG, GIF (and anything else ImageIO reads, e.g. WebP or BMP when a plugin is
 * present). The pixel size is checked from the header before any pixel data is decoded, which stops
 * decompression bombs. GIF frames are composited with correct disposal handling.
 */
public final class MediaDecoder {

    /** Browsers treat GIF delays below 20 ms as 100 ms; we do the same so old GIFs play at the intended speed. */
    private static final int MIN_DELAY_MS = 20;
    private static final int DEFAULT_DELAY_MS = 100;

    private MediaDecoder() {
    }

    /** Header facts read without decoding pixels. */
    public record Probe(String format, int width, int height) {
    }

    public static Probe probe(byte[] data) throws IOException {
        try (ImageInputStream stream = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            ImageReader reader = readerFor(stream);
            try {
                String format = reader.getFormatName().toLowerCase(java.util.Locale.ROOT);
                boolean gif = format.equals("gif");
                reader.setInput(stream, !gif, !gif);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (gif) {
                    int[] canvas = gifCanvasSize(reader, width, height);
                    width = canvas[0];
                    height = canvas[1];
                }
                return new Probe(format, width, height);
            } finally {
                reader.dispose();
            }
        }
    }

    /** Receives composited frames one at a time. The pixel array is a fresh copy the sink may keep. */
    @FunctionalInterface
    public interface FrameSink {
        void accept(int[] argb, int width, int height, int delayMs) throws IOException;
    }

    /** Header facts plus the first composited frame, for fast previews without decoding an entire GIF. */
    public record Preview(int width, int height, int frameCount, int[] firstFrame) {
    }

    /** Decodes only the first frame and counts total frames without decoding the rest of a GIF. */
    public static Preview decodePreview(byte[] data, int maxSide) throws IOException {
        try (ImageInputStream stream = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            ImageReader reader = readerFor(stream);
            try {
                String format = reader.getFormatName().toLowerCase(java.util.Locale.ROOT);
                boolean gif = format.equals("gif");
                reader.setInput(stream, false, false);
                int frameCount = gif ? Math.max(1, reader.getNumImages(true)) : 1;
                if (gif) {
                    int[] canvasSize = gifCanvasSize(reader, reader.getWidth(0), reader.getHeight(0));
                    checkSide(canvasSize[0], canvasSize[1], maxSide);
                    checkSide(reader.getWidth(0), reader.getHeight(0), maxSide);
                    BufferedImage frame = reader.read(0);
                    IIOMetadata meta = reader.getImageMetadata(0);
                    Node root = meta.getAsTree("javax_imageio_gif_image_1.0");
                    Node descriptor = child(root, "ImageDescriptor");
                    int left = descriptor == null ? 0 : intAttr(descriptor, "imageLeftPosition", 0);
                    int top = descriptor == null ? 0 : intAttr(descriptor, "imageTopPosition", 0);
                    int[] canvas = new int[canvasSize[0] * canvasSize[1]];
                    draw(canvas, canvasSize[0], canvasSize[1], frame, left, top);
                    return new Preview(canvasSize[0], canvasSize[1], frameCount, canvas);
                }
                checkSide(reader.getWidth(0), reader.getHeight(0), maxSide);
                BufferedImage image = reader.read(0);
                return new Preview(image.getWidth(), image.getHeight(), 1, toArgb(image));
            } finally {
                reader.dispose();
            }
        }
    }

    /** Number of frames (1 for still images). Scans the file without decoding pixels. */
    public static int countFrames(byte[] data) throws IOException {
        try (ImageInputStream stream = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            ImageReader reader = readerFor(stream);
            try {
                reader.setInput(stream, false, false);
                return Math.max(1, reader.getNumImages(true));
            } finally {
                reader.dispose();
            }
        }
    }

    /**
     * Decodes all frames into memory.
     *
     * @param maxSide        largest allowed width or height of the source
     * @param maxFrames      largest allowed frame count
     * @param maxTotalPixels largest allowed sum of pixels over all frames (memory guard)
     */
    public static DecodedMedia decode(byte[] data, int maxSide, int maxFrames, long maxTotalPixels)
            throws IOException {
        List<int[]> frames = new ArrayList<>();
        List<Integer> delays = new ArrayList<>();
        int[] size = new int[2];
        long[] total = new long[1];
        decodeFrames(data, maxSide, maxFrames, (argb, width, height, delayMs) -> {
            total[0] += (long) width * height;
            if (total[0] > maxTotalPixels) {
                throw new IOException("Animation too large (" + frames.size() + "+ frames of " + width + "×" + height
                        + ")");
            }
            size[0] = width;
            size[1] = height;
            frames.add(argb);
            delays.add(delayMs);
        });
        int[] delayArray = frames.size() == 1 ? new int[]{0} : delays.stream().mapToInt(Integer::intValue).toArray();
        return new DecodedMedia(size[0], size[1], frames, delayArray);
    }

    /** Streams frames to {@code sink}. Still images produce exactly one frame with delay 0. */
    public static void decodeFrames(byte[] data, int maxSide, int maxFrames, FrameSink sink) throws IOException {
        try (ImageInputStream stream = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            ImageReader reader = readerFor(stream);
            try {
                reader.setInput(stream, false, false);
                String format = reader.getFormatName().toLowerCase(java.util.Locale.ROOT);
                if (format.equals("gif")) {
                    decodeGif(reader, maxSide, maxFrames, sink);
                    return;
                }
                checkSide(reader.getWidth(0), reader.getHeight(0), maxSide);
                BufferedImage image = reader.read(0);
                sink.accept(toArgb(image), image.getWidth(), image.getHeight(), 0);
            } finally {
                reader.dispose();
            }
        }
    }

    private static ImageReader readerFor(ImageInputStream stream) throws IOException {
        if (stream == null) {
            throw new IOException("Cannot read data");
        }
        Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
        if (!readers.hasNext()) {
            throw new IOException("Unknown image format");
        }
        return readers.next();
    }

    private static void checkSide(int width, int height, int maxSide) throws IOException {
        if (width <= 0 || height <= 0) {
            throw new IOException("Empty image");
        }
        if (width > maxSide || height > maxSide) {
            throw new IOException("Image is " + width + "×" + height + ", limit is " + maxSide + " per side");
        }
    }

    private static int[] gifCanvasSize(ImageReader reader, int fallbackWidth, int fallbackHeight) throws IOException {
        int canvasWidth = fallbackWidth;
        int canvasHeight = fallbackHeight;
        IIOMetadata streamMeta = reader.getStreamMetadata();
        if (streamMeta != null) {
            Node lsd = child(streamMeta.getAsTree("javax_imageio_gif_stream_1.0"), "LogicalScreenDescriptor");
            if (lsd != null) {
                canvasWidth = Math.max(canvasWidth, intAttr(lsd, "logicalScreenWidth", canvasWidth));
                canvasHeight = Math.max(canvasHeight, intAttr(lsd, "logicalScreenHeight", canvasHeight));
            }
        }
        return new int[]{canvasWidth, canvasHeight};
    }

    private static void decodeGif(ImageReader reader, int maxSide, int maxFrames, FrameSink sink) throws IOException {
        int[] canvasSize = gifCanvasSize(reader, reader.getWidth(0), reader.getHeight(0));
        int canvasWidth = canvasSize[0];
        int canvasHeight = canvasSize[1];
        checkSide(canvasWidth, canvasHeight, maxSide);

        int[] canvas = new int[canvasWidth * canvasHeight];
        int count = 0;
        for (int index = 0; ; index++) {
            int frameWidth;
            int frameHeight;
            try {
                frameWidth = reader.getWidth(index);
                frameHeight = reader.getHeight(index);
            } catch (IndexOutOfBoundsException end) {
                break;
            } catch (IOException broken) {
                if (index == 0) {
                    throw broken;
                }
                break; // Truncated GIF: keep the frames that decoded, like browsers do.
            }
            if (count >= maxFrames) {
                throw new IOException("GIF has more than " + maxFrames + " frames");
            }
            checkSide(frameWidth, frameHeight, maxSide);
            BufferedImage frame;
            IIOMetadata meta;
            try {
                frame = reader.read(index);
                meta = reader.getImageMetadata(index);
            } catch (IndexOutOfBoundsException end) {
                break;
            } catch (IOException broken) {
                if (index == 0) {
                    throw broken;
                }
                break; // Truncated GIF: keep the frames that decoded, like browsers do.
            }
            Node root = meta.getAsTree("javax_imageio_gif_image_1.0");
            Node descriptor = child(root, "ImageDescriptor");
            Node control = child(root, "GraphicControlExtension");
            int left = descriptor == null ? 0 : intAttr(descriptor, "imageLeftPosition", 0);
            int top = descriptor == null ? 0 : intAttr(descriptor, "imageTopPosition", 0);
            String disposal = control == null ? "none" : attr(control, "disposalMethod", "none");
            int delay = control == null ? 0 : intAttr(control, "delayTime", 0) * 10;

            int[] previous = disposal.equals("restoreToPrevious") ? canvas.clone() : null;
            draw(canvas, canvasWidth, canvasHeight, frame, left, top);
            sink.accept(canvas.clone(), canvasWidth, canvasHeight, delay < MIN_DELAY_MS ? DEFAULT_DELAY_MS : delay);
            count++;

            if (disposal.equals("restoreToBackgroundColor")) {
                clear(canvas, canvasWidth, canvasHeight, left, top, frame.getWidth(), frame.getHeight());
            } else if (previous != null) {
                canvas = previous;
            }
        }
        if (count == 0) {
            throw new IOException("GIF has no frames");
        }
    }

    private static void draw(int[] canvas, int cw, int ch, BufferedImage frame, int left, int top) {
        int fw = frame.getWidth();
        int fh = frame.getHeight();
        int[] pixels = frame.getRGB(0, 0, fw, fh, null, 0, fw);
        for (int y = 0; y < fh; y++) {
            int cy = top + y;
            if (cy < 0 || cy >= ch) {
                continue;
            }
            for (int x = 0; x < fw; x++) {
                int cx = left + x;
                if (cx < 0 || cx >= cw) {
                    continue;
                }
                int argb = pixels[y * fw + x];
                if ((argb >>> 24) != 0) {
                    canvas[cy * cw + cx] = argb;
                }
            }
        }
    }

    private static void clear(int[] canvas, int cw, int ch, int left, int top, int w, int h) {
        for (int y = Math.max(0, top); y < Math.min(ch, top + h); y++) {
            for (int x = Math.max(0, left); x < Math.min(cw, left + w); x++) {
                canvas[y * cw + x] = 0;
            }
        }
    }

    public static int[] toArgb(BufferedImage image) {
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }

    private static Node child(Node parent, String name) {
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node.getNodeName().equals(name)) {
                return node;
            }
        }
        return null;
    }

    private static String attr(Node node, String name, String fallback) {
        if (node instanceof IIOMetadataNode element && element.hasAttribute(name)) {
            return element.getAttribute(name);
        }
        Node item = node.getAttributes() == null ? null : node.getAttributes().getNamedItem(name);
        return item == null ? fallback : item.getNodeValue();
    }

    private static int intAttr(Node node, String name, int fallback) {
        try {
            return Integer.parseInt(attr(node, name, Integer.toString(fallback)));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
