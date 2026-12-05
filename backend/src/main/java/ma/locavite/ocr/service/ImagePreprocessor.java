package ma.locavite.ocr.service;

import java.io.InputStream;

public interface ImagePreprocessor {

    PreprocessedImage preprocess(InputStream inputStream);
}
