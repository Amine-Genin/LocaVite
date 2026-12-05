package ma.locavite.ocr.service;

import java.awt.image.BufferedImage;

public interface OcrEngine {

    OcrRawResult recognize(BufferedImage image);
}
