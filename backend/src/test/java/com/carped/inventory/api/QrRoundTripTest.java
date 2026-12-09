package com.carped.inventory.api;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import org.junit.jupiter.api.Test;
import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** El QR impreso debe poder leerse y apuntar a la ficha: es lo que el escáner de la cámara decodifica. */
class QrRoundTripTest extends ApiTest {
    @Test void qrImageDecodesToTheAssetUrl() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long loc = newLocation(t, null, "ALMACEN", "A-" + uid());
        long a = newAsset(t, cat, loc, "Taladro QR");
        String publicId = read(get(t, "/api/v1/assets/" + a), "$.publicId");
        byte[] png = get(t, "/api/v1/assets/" + a + "/qr.png").andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        Files.write(Path.of("target", "qr-sample.png"), png);   // lo lee también el decodificador JS de la app (jsQR)
        var img = ImageIO.read(new ByteArrayInputStream(png));
        String text = new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(img.getWidth(), img.getHeight(), img.getRGB(0, 0, img.getWidth(), img.getHeight(), null, 0, img.getWidth()))))).getText();
        assertTrue(text.endsWith("/a/" + publicId), text);
        Files.writeString(Path.of("target", "qr-sample.txt"), text);
    }
}
