package ma.locavite.ocr.service;

import ma.locavite.ocr.config.OcrProperties;
import net.sourceforge.tess4j.ITessAPI;
import net.sourceforge.tess4j.ITesseract;
import net.sourceforge.tess4j.Word;
import org.junit.jupiter.api.Test;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class Tess4jOcrEngineTest {

    @Test
    void recognize_configuresMultilingualFraAraAndComputesConfidence() throws Exception {
        OcrProperties properties = new OcrProperties();
        properties.getTesseract().setLanguage("fra+ara");
        properties.getTesseract().setPageSegMode(6);
        properties.getTesseract().setOcrEngineMode(3);

        ITesseract mockTesseract = mock(ITesseract.class);
        BufferedImage img = new BufferedImage(200, 100, BufferedImage.TYPE_BYTE_GRAY);

        when(mockTesseract.doOCR(img)).thenReturn("CARTE NATIONALE AB123456");
        when(mockTesseract.getWords(img, ITessAPI.TessPageIteratorLevel.RIL_WORD)).thenReturn(List.of(
                new Word("CARTE", 90.0f, new Rectangle(0, 0, 10, 10)),
                new Word("AB123456", 84.0f, new Rectangle(20, 0, 10, 10))
        ));

        Tess4jOcrEngine engine = new Tess4jOcrEngine(properties, () -> mockTesseract);
        OcrRawResult result = engine.recognize(img);

        verify(mockTesseract).setLanguage("fra+ara");
        verify(mockTesseract).setPageSegMode(6);
        verify(mockTesseract).setOcrEngineMode(3);
        assertThat(result.texteBrut()).isEqualTo("CARTE NATIONALE AB123456");
        assertThat(result.engineConfidence()).isEqualTo(0.87);
    }
}
