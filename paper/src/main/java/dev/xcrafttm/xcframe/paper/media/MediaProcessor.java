package dev.xcrafttm.xcframe.paper.media;

import dev.xcrafttm.xcframe.common.media.MediaDecoder;
import dev.xcrafttm.xcframe.common.model.MediaType;
import dev.xcrafttm.xcframe.paper.config.PluginConfig;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

/**
 * Turns an uploaded or downloaded file into what the library stores: checked, scaled to the configured maximum and
 * re-encoded (which also strips metadata such as EXIF locations). GIFs that already fit are kept byte for byte.
 */
public final class MediaProcessor {

    /** Result of processing; {@code data} is what gets hashed and stored. */
    public record Processed(byte[] data, MediaType type, int width, int height, int frameCount, long durationMs) {
    }

    /** Limits taken from the config, separate so tests need no Bukkit config. */
    public record Settings(java.util.Set<String> allowedFormats, int maxSourceSide, int maxPixelSize,
                           int gifMaxPixelSize, int gifMaxFrames, long gifMaxTotalPixels) {

        public static Settings of(PluginConfig config) {
            return new Settings(config.allowedFormats(), config.maxSourcePixelSize(), config.maxPixelSize(),
                    config.gifMaxPixelSize(), config.gifMaxFrames(), config.gifMaxTotalPixels());
        }
    }

    private MediaProcessor() {
    }

    public static Processed process(byte[] raw, Settings settings) throws IOException {
        MediaDecoder.Probe probe = MediaDecoder.probe(raw);
        String format = probe.format().equals("jpg") ? "jpeg" : probe.format();
        if (!settings.allowedFormats().contains(format)) {
            throw new IOException("Format " + format + " is not allowed");
        }
        if (probe.width() > settings.maxSourceSide() || probe.height() > settings.maxSourceSide()) {
            throw new IOException("Image is " + probe.width() + "×" + probe.height() + ", limit is "
                    + settings.maxSourceSide() + " per side");
        }
        if (format.equals("gif")) {
            return processGif(raw, probe, settings);
        }
        return processStill(raw, format, settings);
    }

    private static Processed processStill(byte[] raw, String format, Settings settings) throws IOException {
        int[][] holder = new int[1][];
        int[] size = new int[2];
        MediaDecoder.decodeFrames(raw, settings.maxSourceSide(), 1, (argb, width, height, delay) -> {
            holder[0] = argb;
            size[0] = width;
            size[1] = height;
        });
        return encodeStill(holder[0], size[0], size[1], format.equals("jpeg"), settings.maxPixelSize());
    }

    static Processed encodeStill(int[] argb, int width, int height, boolean preferJpeg, int maxSide)
            throws IOException {
        BufferedImage image = ImageScaler.fromArgb(argb, width, height);
        int[] target = ImageScaler.fit(width, height, maxSide);
        image = ImageScaler.scale(image, target[0], target[1]);
        int[] pixels = MediaDecoder.toArgb(image);
        boolean alpha = ImageScaler.hasAlpha(pixels);
        if (preferJpeg && !alpha) {
            BufferedImage rgb = new BufferedImage(target[0], target[1], BufferedImage.TYPE_INT_RGB);
            rgb.setRGB(0, 0, target[0], target[1], pixels, 0, target[0]);
            return new Processed(writeJpeg(rgb), MediaType.JPEG, target[0], target[1], 1, 0);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return new Processed(out.toByteArray(), MediaType.PNG, target[0], target[1], 1, 0);
    }

    private static byte[] writeJpeg(BufferedImage image) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ImageOutputStream out = ImageIO.createImageOutputStream(bytes)) {
            writer.setOutput(out);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0.92f);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }

    private static Processed processGif(byte[] raw, MediaDecoder.Probe probe, Settings settings) throws IOException {
        int count = MediaDecoder.countFrames(raw);
        if (count > settings.gifMaxFrames()) {
            throw new IOException("GIF has " + count + " frames, limit is " + settings.gifMaxFrames());
        }
        // Pick the stored size before decoding so memory never exceeds the pixel budget.
        int[] target = ImageScaler.fit(probe.width(), probe.height(), settings.gifMaxPixelSize());
        long pixels = (long) target[0] * target[1] * count;
        if (pixels > settings.gifMaxTotalPixels()) {
            double factor = Math.sqrt((double) settings.gifMaxTotalPixels() / pixels);
            target = new int[]{Math.max(1, (int) Math.floor(target[0] * factor)),
                    Math.max(1, (int) Math.floor(target[1] * factor))};
        }
        int width = target[0];
        int height = target[1];
        List<int[]> frames = new ArrayList<>();
        List<Integer> delays = new ArrayList<>();
        boolean[] scaled = new boolean[1];
        MediaDecoder.decodeFrames(raw, settings.maxSourceSide(), settings.gifMaxFrames(),
                (argb, w, h, delay) -> {
                    int[] frame = argb;
                    if (w != width || h != height) {
                        frame = MediaDecoder.toArgb(ImageScaler.scale(ImageScaler.fromArgb(argb, w, h),
                                width, height));
                        scaled[0] = true;
                    }
                    frames.add(frame);
                    delays.add(delay);
                });
        if (frames.size() == 1) {
            return encodeStill(frames.get(0), width, height, false, settings.maxPixelSize());
        }
        int[] delayArray = delays.stream().mapToInt(Integer::intValue).toArray();
        long duration = 0;
        for (int d : delayArray) {
            duration += d;
        }
        byte[] data = scaled[0] ? GifEncoder.encode(frames, delayArray, width, height) : raw;
        return new Processed(data, MediaType.GIF, width, height, frames.size(), duration);
    }
}
