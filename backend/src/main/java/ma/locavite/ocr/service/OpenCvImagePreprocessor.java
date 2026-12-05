package ma.locavite.ocr.service;

import ma.locavite.ocr.config.OcrProperties;
import ma.locavite.ocr.exception.OcrUnrecognizedDocumentException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.opencv.core.*;
import org.opencv.imgproc.Imgproc;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

@Component
public class OpenCvImagePreprocessor implements ImagePreprocessor {

    private static final Logger log = LoggerFactory.getLogger(OpenCvImagePreprocessor.class);
    private static final boolean OPENCV_AVAILABLE = initOpenCv();

    private final OcrProperties properties;

    public OpenCvImagePreprocessor(OcrProperties properties) {
        this.properties = properties;
    }

    private static boolean initOpenCv() {
        try {
            nu.pattern.OpenCV.loadLocally();
            return true;
        } catch (Throwable ex) {
            log.warn("Bibliothèque native OpenCV indisponible, utilisation du prétraitement Java2D : {}", ex.getMessage());
            return false;
        }
    }

    public static boolean isOpenCvAvailable() {
        return OPENCV_AVAILABLE;
    }

    @Override
    public PreprocessedImage preprocess(InputStream inputStream) {
        if (inputStream == null) {
            throw new OcrUnrecognizedDocumentException("Flux document null ou vide");
        }
        byte[] bytes;
        try {
            bytes = inputStream.readAllBytes();
        } catch (IOException ex) {
            throw new OcrUnrecognizedDocumentException("Impossible de lire les octets du document");
        }
        if (bytes.length == 0) {
            throw new OcrUnrecognizedDocumentException("Le fichier fourni est vide");
        }

        BufferedImage source = decodeDocumentToImage(bytes);
        if (OPENCV_AVAILABLE) {
            return preprocessWithOpenCv(source);
        }
        return preprocessWithJava2D(source);
    }

    BufferedImage decodeDocumentToImage(byte[] bytes) {
        if (isPdf(bytes)) {
            try (PDDocument pdf = Loader.loadPDF(bytes)) {
                if (pdf.getNumberOfPages() == 0) {
                    throw new OcrUnrecognizedDocumentException("Le document PDF ne contient aucune page");
                }
                PDFRenderer renderer = new PDFRenderer(pdf);
                return renderer.renderImageWithDPI(0, 300f);
            } catch (OcrUnrecognizedDocumentException ex) {
                throw ex;
            } catch (Exception ex) {
                throw new OcrUnrecognizedDocumentException("Document PDF illisible ou corrompu");
            }
        }
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
            if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
                throw new OcrUnrecognizedDocumentException("Format d'image non reconnu ou fichier corrompu");
            }
            return image;
        } catch (OcrUnrecognizedDocumentException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new OcrUnrecognizedDocumentException("Erreur lors du décodage de l'image");
        }
    }

    private boolean isPdf(byte[] bytes) {
        if (bytes.length < 4) {
            return false;
        }
        String header = new String(bytes, 0, 4, StandardCharsets.US_ASCII);
        return "%PDF".equals(header);
    }

    private PreprocessedImage preprocessWithOpenCv(BufferedImage source) {
        Mat bgr = toBgrMat(source);
        Mat resized = new Mat();
        Mat gray = new Mat();
        Mat deskewed = new Mat();
        Mat blurred = new Mat();
        Mat binary = new Mat();
        try {
            int targetWidth = Math.max(400, properties.getPreprocessing().getTargetWidth());
            if (bgr.cols() != targetWidth) {
                double scale = (double) targetWidth / bgr.cols();
                int targetHeight = Math.max(1, (int) Math.round(bgr.rows() * scale));
                int interpolation = scale > 1.0 ? Imgproc.INTER_CUBIC : Imgproc.INTER_AREA;
                Imgproc.resize(bgr, resized, new Size(targetWidth, targetHeight), 0, 0, interpolation);
            } else {
                bgr.copyTo(resized);
            }

            Imgproc.cvtColor(resized, gray, Imgproc.COLOR_BGR2GRAY);
            double blurVariance = computeLaplacianVarianceOpenCv(gray);
            boolean blurry = blurVariance < properties.getPreprocessing().getMinBlurVariance();

            double angle = 0.0;
            if (properties.getPreprocessing().isDeskewEnabled()) {
                angle = estimateSkewAngleOpenCv(gray);
                if (Math.abs(angle) > 0.5 && Math.abs(angle) < 45.0) {
                    org.opencv.core.Point center = new org.opencv.core.Point(gray.cols() / 2.0, gray.rows() / 2.0);
                    Mat rotationMatrix = Imgproc.getRotationMatrix2D(center, angle, 1.0);
                    Imgproc.warpAffine(gray, deskewed, rotationMatrix, gray.size(), Imgproc.INTER_CUBIC,
                            Core.BORDER_REPLICATE, new Scalar(255));
                    rotationMatrix.release();
                } else {
                    gray.copyTo(deskewed);
                }
            } else {
                gray.copyTo(deskewed);
            }

            Imgproc.GaussianBlur(deskewed, blurred, new Size(3, 3), 0);
            Imgproc.adaptiveThreshold(blurred, binary, 255,
                    Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY, 25, 11);

            double qualityScore = computeQualityScore(source.getWidth(), source.getHeight(), blurVariance);
            return new PreprocessedImage(toGrayBufferedImage(binary), qualityScore, blurVariance, angle, blurry);
        } finally {
            bgr.release();
            resized.release();
            gray.release();
            deskewed.release();
            blurred.release();
            binary.release();
        }
    }

    private double computeLaplacianVarianceOpenCv(Mat gray) {
        Mat laplacian = new Mat();
        MatOfDouble mean = new MatOfDouble();
        MatOfDouble stdDev = new MatOfDouble();
        try {
            Imgproc.Laplacian(gray, laplacian, CvType.CV_64F);
            Core.meanStdDev(laplacian, mean, stdDev);
            double sd = stdDev.toArray().length > 0 ? stdDev.toArray()[0] : 0.0;
            return sd * sd;
        } finally {
            laplacian.release();
            mean.release();
            stdDev.release();
        }
    }

    private double estimateSkewAngleOpenCv(Mat gray) {
        Mat thresh = new Mat();
        Mat nonZero = new Mat();
        try {
            Imgproc.threshold(gray, thresh, 0, 255, Imgproc.THRESH_BINARY_INV | Imgproc.THRESH_OTSU);
            Core.findNonZero(thresh, nonZero);
            if (nonZero.empty() || nonZero.rows() < 20) {
                return 0.0;
            }
            MatOfPoint2f points = new MatOfPoint2f();
            nonZero.convertTo(points, CvType.CV_32FC2);
            try {
                RotatedRect box = Imgproc.minAreaRect(points);
                double angle = box.angle;
                if (angle < -45.0) {
                    angle += 90.0;
                } else if (angle > 45.0) {
                    angle -= 90.0;
                }
                return angle;
            } finally {
                points.release();
            }
        } finally {
            thresh.release();
            nonZero.release();
        }
    }

    private PreprocessedImage preprocessWithJava2D(BufferedImage source) {
        int targetWidth = Math.max(400, properties.getPreprocessing().getTargetWidth());
        double scale = (double) targetWidth / Math.max(1, source.getWidth());
        int targetHeight = Math.max(1, (int) Math.round(source.getHeight() * scale));

        BufferedImage gray = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g2d = gray.createGraphics();
        g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g2d.drawImage(source, 0, 0, targetWidth, targetHeight, null);
        g2d.dispose();

        double blurVariance = computeJava2DLaplacianVariance(gray);
        boolean blurry = blurVariance < properties.getPreprocessing().getMinBlurVariance();
        BufferedImage binary = binarizeOtsu(gray);
        double qualityScore = computeQualityScore(source.getWidth(), source.getHeight(), blurVariance);
        return new PreprocessedImage(binary, qualityScore, blurVariance, 0.0, blurry);
    }

    private double computeJava2DLaplacianVariance(BufferedImage gray) {
        int w = gray.getWidth();
        int h = gray.getHeight();
        if (w < 3 || h < 3) {
            return 0.0;
        }
        byte[] data = ((DataBufferByte) gray.getRaster().getDataBuffer()).getData();
        double sum = 0.0;
        double sumSq = 0.0;
        int count = 0;
        for (int y = 1; y < h - 1; y++) {
            int rowOffset = y * w;
            for (int x = 1; x < w - 1; x++) {
                int idx = rowOffset + x;
                int center = data[idx] & 0xFF;
                int lap = (data[idx - 1] & 0xFF)
                        + (data[idx + 1] & 0xFF)
                        + (data[idx - w] & 0xFF)
                        + (data[idx + w] & 0xFF)
                        - 4 * center;
                sum += lap;
                sumSq += (double) lap * lap;
                count++;
            }
        }
        if (count == 0) {
            return 0.0;
        }
        double mean = sum / count;
        return Math.max(0.0, (sumSq / count) - (mean * mean));
    }

    private BufferedImage binarizeOtsu(BufferedImage gray) {
        int w = gray.getWidth();
        int h = gray.getHeight();
        byte[] data = ((DataBufferByte) gray.getRaster().getDataBuffer()).getData();
        int[] hist = new int[256];
        for (byte b : data) {
            hist[b & 0xFF]++;
        }
        int total = data.length;
        double sum = 0;
        for (int i = 0; i < 256; i++) {
            sum += i * hist[i];
        }
        double sumB = 0;
        int wB = 0;
        double maxVar = -1;
        int threshold = 128;
        for (int t = 0; t < 256; t++) {
            wB += hist[t];
            if (wB == 0) continue;
            int wF = total - wB;
            if (wF == 0) break;
            sumB += t * hist[t];
            double mB = sumB / wB;
            double mF = (sum - sumB) / wF;
            double between = (double) wB * wF * (mB - mF) * (mB - mF);
            if (between > maxVar) {
                maxVar = between;
                threshold = t;
            }
        }

        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY);
        byte[] outData = ((DataBufferByte) out.getRaster().getDataBuffer()).getData();
        for (int i = 0; i < data.length; i++) {
            outData[i] = (data[i] & 0xFF) > threshold ? (byte) 255 : (byte) 0;
        }
        return out;
    }

    private double computeQualityScore(int width, int height, double blurVariance) {
        double resolutionFactor = Math.min(1.0, Math.min(width / 600.0, height / 350.0));
        double minVar = Math.max(1.0, properties.getPreprocessing().getMinBlurVariance());
        double sharpnessFactor = Math.min(1.0, blurVariance / (minVar * 2.0));
        double score = 0.4 * resolutionFactor + 0.6 * sharpnessFactor;
        return Math.max(0.1, Math.min(1.0, Math.round(score * 100.0) / 100.0));
    }

    private Mat toBgrMat(BufferedImage source) {
        BufferedImage bgrImage = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_3BYTE_BGR);
        Graphics2D g = bgrImage.createGraphics();
        g.drawImage(source, 0, 0, null);
        g.dispose();
        byte[] pixels = ((DataBufferByte) bgrImage.getRaster().getDataBuffer()).getData();
        Mat mat = new Mat(source.getHeight(), source.getWidth(), CvType.CV_8UC3);
        mat.put(0, 0, pixels);
        return mat;
    }

    private BufferedImage toGrayBufferedImage(Mat gray) {
        byte[] data = new byte[gray.rows() * gray.cols()];
        gray.get(0, 0, data);
        BufferedImage out = new BufferedImage(gray.cols(), gray.rows(), BufferedImage.TYPE_BYTE_GRAY);
        System.arraycopy(data, 0, ((DataBufferByte) out.getRaster().getDataBuffer()).getData(), 0, data.length);
        return out;
    }
}
