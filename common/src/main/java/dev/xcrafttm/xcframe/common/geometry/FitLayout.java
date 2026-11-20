package dev.xcrafttm.xcframe.common.geometry;

import dev.xcrafttm.xcframe.common.model.FitMode;

/**
 * Which part of the frame rectangle is drawn and which part of the texture goes there.
 *
 * <p>Quad coordinates are fractions of the frame (0..1, v up). Texture coordinates are fractions of the image
 * (0..1, v down, as in image rows). The quad's top edge ({@code quadV1}) shows texture row {@code texV0}.
 */
public record FitLayout(double quadU0, double quadV0, double quadU1, double quadV1,
                        double texU0, double texV0, double texU1, double texV1) {

    public static final FitLayout FULL = new FitLayout(0, 0, 1, 1, 0, 0, 1, 1);

    public static FitLayout of(FitMode mode, double frameWidth, double frameHeight, int imageWidth, int imageHeight) {
        if (mode == FitMode.STRETCH || imageWidth <= 0 || imageHeight <= 0 || frameWidth <= 0 || frameHeight <= 0) {
            return FULL;
        }
        double frameAspect = frameWidth / frameHeight;
        double imageAspect = (double) imageWidth / imageHeight;
        boolean imageWider = imageAspect > frameAspect;
        if (mode == FitMode.FIT) {
            if (imageWider) {
                double h = frameAspect / imageAspect;
                return new FitLayout(0, (1 - h) / 2, 1, (1 + h) / 2, 0, 0, 1, 1);
            }
            double w = imageAspect / frameAspect;
            return new FitLayout((1 - w) / 2, 0, (1 + w) / 2, 1, 0, 0, 1, 1);
        }
        if (imageWider) {
            double visible = frameAspect / imageAspect;
            return new FitLayout(0, 0, 1, 1, (1 - visible) / 2, 0, (1 + visible) / 2, 1);
        }
        double visible = imageAspect / frameAspect;
        return new FitLayout(0, 0, 1, 1, 0, (1 - visible) / 2, 1, (1 + visible) / 2);
    }

    /**
     * Texture coordinate for a point of the frame given as fractions, or {@code null} if the point lies outside the
     * drawn quad (the empty bars of FIT).
     */
    public double[] texCoord(double fu, double fv) {
        if (fu < quadU0 || fu > quadU1 || fv < quadV0 || fv > quadV1) {
            return null;
        }
        double su = (fu - quadU0) / (quadU1 - quadU0);
        double sv = (fv - quadV0) / (quadV1 - quadV0);
        return new double[]{texU0 + (texU1 - texU0) * su, texV0 + (texV1 - texV0) * (1 - sv)};
    }
}
