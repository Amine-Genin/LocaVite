package ma.locavite.ocr.service;

import ma.locavite.ocr.config.OcrProperties;
import ma.locavite.ocr.exception.OcrUnrecognizedDocumentException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OpenCvImagePreprocessorTest {

    private final OpenCvImagePreprocessor preprocessor = new OpenCvImagePreprocessor(new OcrProperties());

    @Test
    void preprocess_resizesAndBinarizesSharpDocumentImage() throws Exception {
        BufferedImage input = new BufferedImage(800, 500, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = input.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 800, 500);
        g.setColor(Color.BLACK);
        g.setFont(new Font("SansSerif", Font.BOLD, 34));
        g.drawString("ROYAUME DU MAROC", 80, 120);
        g.drawString("CIN AB123456", 80, 200);
        g.drawString("BENALI AHMED", 80, 280);
        g.dispose();

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(input, "png", baos);

        PreprocessedImage result = preprocessor.preprocess(new ByteArrayInputStream(baos.toByteArray()));

        assertThat(result.image()).isNotNull();
        assertThat(result.image().getWidth()).isEqualTo(1600);
        assertThat(result.image().getHeight()).isEqualTo(1000);
        assertThat(result.blurVariance()).isGreaterThan(60.0);
        assertThat(result.blurry()).isFalse();
        assertThat(result.qualityScore()).isGreaterThan(0.5);
    }

    @Test
    void preprocess_marksUniformBlankOrBlurryImageAsBlurry() throws Exception {
        BufferedImage flat = new BufferedImage(400, 250, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = flat.createGraphics();
        g.setColor(new Color(210, 210, 210));
        g.fillRect(0, 0, 400, 250);
        g.dispose();

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(flat, "png", baos);

        PreprocessedImage result = preprocessor.preprocess(new ByteArrayInputStream(baos.toByteArray()));

        assertThat(result.blurry()).isTrue();
        assertThat(result.blurVariance()).isLessThan(60.0);
    }

    @Test
    void preprocess_rendersPdfDocumentViaPdfBox() throws Exception {
        ByteArrayOutputStream pdfOut = new ByteArrayOutputStream();
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD), 18);
                cs.newLineAtOffset(50, 700);
                cs.showText("PERMIS DE CONDUIRE 12/345678");
                cs.endText();
            }
            doc.save(pdfOut);
        }

        PreprocessedImage result = preprocessor.preprocess(new ByteArrayInputStream(pdfOut.toByteArray()));
        assertThat(result.image()).isNotNull();
        assertThat(result.image().getWidth()).isEqualTo(1600);
    }

    @Test
    void preprocess_rejectsEmptyOrInvalidBytes() {
        assertThatThrownBy(() -> preprocessor.preprocess(new ByteArrayInputStream(new byte[0])))
                .isInstanceOf(OcrUnrecognizedDocumentException.class);
        assertThatThrownBy(() -> preprocessor.preprocess(new ByteArrayInputStream("not-an-image".getBytes())))
                .isInstanceOf(OcrUnrecognizedDocumentException.class);
    }
}
