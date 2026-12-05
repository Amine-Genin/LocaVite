package ma.locavite.ocr.config;

import ma.locavite.ocr.domain.OcrProvider;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "ocr")
public class OcrProperties {

    private OcrProvider engine = OcrProvider.TESSERACT;
    private double confidenceThreshold = 0.7;
    private Tesseract tesseract = new Tesseract();
    private Preprocessing preprocessing = new Preprocessing();

    public OcrProvider getEngine() {
        return engine;
    }

    public void setEngine(OcrProvider engine) {
        this.engine = engine;
    }

    public double getConfidenceThreshold() {
        return confidenceThreshold;
    }

    public void setConfidenceThreshold(double confidenceThreshold) {
        this.confidenceThreshold = confidenceThreshold;
    }

    public Tesseract getTesseract() {
        return tesseract;
    }

    public void setTesseract(Tesseract tesseract) {
        this.tesseract = tesseract;
    }

    public Preprocessing getPreprocessing() {
        return preprocessing;
    }

    public void setPreprocessing(Preprocessing preprocessing) {
        this.preprocessing = preprocessing;
    }

    public static class Tesseract {
        private String datapath = "";
        private String language = "fra+ara";
        private int pageSegMode = 6;
        private int ocrEngineMode = 3;

        public String getDatapath() {
            return datapath;
        }

        public void setDatapath(String datapath) {
            this.datapath = datapath;
        }

        public String getLanguage() {
            return language;
        }

        public void setLanguage(String language) {
            this.language = language;
        }

        public int getPageSegMode() {
            return pageSegMode;
        }

        public void setPageSegMode(int pageSegMode) {
            this.pageSegMode = pageSegMode;
        }

        public int getOcrEngineMode() {
            return ocrEngineMode;
        }

        public void setOcrEngineMode(int ocrEngineMode) {
            this.ocrEngineMode = ocrEngineMode;
        }
    }

    public static class Preprocessing {
        private int targetWidth = 1600;
        private double minBlurVariance = 60.0;
        private boolean deskewEnabled = true;

        public int getTargetWidth() {
            return targetWidth;
        }

        public void setTargetWidth(int targetWidth) {
            this.targetWidth = targetWidth;
        }

        public double getMinBlurVariance() {
            return minBlurVariance;
        }

        public void setMinBlurVariance(double minBlurVariance) {
            this.minBlurVariance = minBlurVariance;
        }

        public boolean isDeskewEnabled() {
            return deskewEnabled;
        }

        public void setDeskewEnabled(boolean deskewEnabled) {
            this.deskewEnabled = deskewEnabled;
        }
    }
}
