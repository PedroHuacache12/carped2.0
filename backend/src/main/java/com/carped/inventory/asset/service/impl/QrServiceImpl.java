package com.carped.inventory.asset.service.impl;

import com.carped.inventory.asset.service.QrService;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.UUID;

@Service
public class QrServiceImpl implements QrService {
    private final String baseUrl;

    public QrServiceImpl(@Value("${app.public-url}") String baseUrl) { this.baseUrl = baseUrl.replaceAll("/+$", ""); }

    public String urlFor(UUID publicId) { return baseUrl + "/a/" + publicId; }
    public String locationUrl(UUID publicId) { return baseUrl + "/l/" + publicId; }
    public BitMatrix matrix(UUID publicId) { return matrix(urlFor(publicId)); }
    public byte[] png(UUID publicId, int sizePx) { return png(urlFor(publicId), sizePx); }

    /** Corrección de errores M: tolera suciedad y desgaste propios de una obra. Sin margen: el margen lo dibuja quien imprime. */
    public BitMatrix matrix(String text) {
        try {
            return new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0,
                    Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M, EncodeHintType.MARGIN, 0));
        } catch (WriterException e) { throw new IllegalStateException(e); }
    }

    public byte[] png(String text, int sizePx) {
        BitMatrix m = matrix(text);
        int quiet = 2, n = m.getWidth() + 2 * quiet;
        int scale = Math.max(1, sizePx / n), px = n * scale;
        BufferedImage img = new BufferedImage(px, px, BufferedImage.TYPE_BYTE_BINARY);
        for (int y = 0; y < px; y++)
            for (int x = 0; x < px; x++) {
                int mx = x / scale - quiet, my = y / scale - quiet;
                boolean dark = mx >= 0 && my >= 0 && mx < m.getWidth() && my < m.getHeight() && m.get(mx, my);
                img.setRGB(x, y, dark ? 0x000000 : 0xFFFFFF);
            }
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(img, "png", out);
            return out.toByteArray();
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }
}
