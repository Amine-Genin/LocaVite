package ma.locavite.ocr.service;

import java.awt.image.BufferedImage;

public record PreprocessedImage(
        BufferedImage image,
        double qualityScore,
        double blurVariance,
        double rotationAngle,
        boolean blurry
) {
}
