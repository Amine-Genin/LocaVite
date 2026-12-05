package ma.locavite.ocr.service;

import ma.locavite.ocr.config.OcrProperties;
import ma.locavite.ocr.exception.OcrProcessingException;
import net.sourceforge.tess4j.ITessAPI;
import net.sourceforge.tess4j.ITesseract;
import net.sourceforge.tess4j.Tesseract;
import net.sourceforge.tess4j.TesseractException;
import net.sourceforge.tess4j.Word;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;

@Component
public class Tess4jOcrEngine implements OcrEngine {

    private static final Logger log = LoggerFactory.getLogger(Tess4jOcrEngine.class);

    private static final List<String> DEFAULT_TESSDATA_DIRS = List.of(
            "/usr/share/tesseract-ocr/5/tessdata",
            "/usr/share/tesseract-ocr/4.00/tessdata",
            "/usr/share/tessdata",
            "C:\\Program Files\\Tesseract-OCR\\tessdata"
    );

    private final OcrProperties properties;
    private final Supplier<ITesseract> tesseractFactory;

    @Autowired
    public Tess4jOcrEngine(OcrProperties properties) {
        this(properties, Tesseract::new);
    }

    public Tess4jOcrEngine(OcrProperties properties, Supplier<ITesseract> tesseractFactory) {
        this.properties = properties;
        this.tesseractFactory = tesseractFactory;
    }

    @Override
    public OcrRawResult recognize(BufferedImage image) {
        if (image == null) {
            throw new OcrProcessingException("Image prétraitée manquante pour l'analyse OCR");
        }
        try {
            ITesseract tesseract = buildConfiguredTesseract();
            String text = tesseract.doOCR(image);
            double confidence = estimateWordConfidence(tesseract, image, text);
            return new OcrRawResult(text != null ? text.trim() : "", confidence);
        } catch (TesseractException ex) {
            log.error("Erreur lors de l'exécution OCR Tess4J : {}", ex.getMessage(), ex);
            throw new OcrProcessingException("Échec du moteur OCR Tesseract : " + ex.getMessage(), ex);
        } catch (UnsatisfiedLinkError ex) {
            log.error("Bibliothèque native Tesseract introuvable : {}", ex.getMessage());
            throw new OcrProcessingException(
                    "Moteur natif Tesseract indisponible sur cet environnement (" + ex.getMessage() + ")", ex);
        }
    }

    ITesseract buildConfiguredTesseract() {
        ITesseract tesseract = tesseractFactory.get();
        String language = properties.getTesseract().getLanguage();
        tesseract.setLanguage(language != null && !language.isBlank() ? language : "fra+ara");
        tesseract.setPageSegMode(properties.getTesseract().getPageSegMode());
        tesseract.setOcrEngineMode(properties.getTesseract().getOcrEngineMode());

        String configuredPath = properties.getTesseract().getDatapath();
        if (configuredPath != null && !configuredPath.isBlank()) {
            tesseract.setDatapath(configuredPath);
        } else {
            resolveDefaultDatapath().ifPresent(tesseract::setDatapath);
        }
        return tesseract;
    }

    private java.util.Optional<String> resolveDefaultDatapath() {
        String envPrefix = System.getenv("TESSDATA_PREFIX");
        if (envPrefix != null && !envPrefix.isBlank() && Files.isDirectory(Path.of(envPrefix))) {
            return java.util.Optional.of(envPrefix);
        }
        return DEFAULT_TESSDATA_DIRS.stream()
                .filter(dir -> Files.isDirectory(Path.of(dir)))
                .findFirst();
    }

    private double estimateWordConfidence(ITesseract tesseract, BufferedImage image, String text) {
        try {
            List<Word> words = tesseract.getWords(image, ITessAPI.TessPageIteratorLevel.RIL_WORD);
            if (words != null && !words.isEmpty()) {
                double avg = words.stream()
                        .mapToDouble(Word::getConfidence)
                        .filter(c -> c >= 0)
                        .average()
                        .orElse(0.0);
                return Math.max(0.0, Math.min(1.0, Math.round((avg / 100.0) * 100.0) / 100.0));
            }
        } catch (Throwable ex) {
            log.debug("Impossible de récupérer la confiance par mot Tess4J : {}", ex.getMessage());
        }
        return (text == null || text.isBlank()) ? 0.0 : 0.75;
    }
}
