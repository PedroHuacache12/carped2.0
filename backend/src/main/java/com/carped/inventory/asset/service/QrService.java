package com.carped.inventory.asset.service;

import com.google.zxing.common.BitMatrix;
import java.util.UUID;

public interface QrService {
    /** URL permanente que codifica el QR: solo el UUID público del activo, sin datos personales. */
    String urlFor(UUID publicId);
    /** URL que codifica el QR de un estante o ubicación. */
    String locationUrl(UUID publicId);
    BitMatrix matrix(UUID publicId);
    /** QR de cualquier texto (las ubicaciones usan locationUrl). */
    BitMatrix matrix(String text);
    byte[] png(UUID publicId, int sizePx);
    byte[] png(String text, int sizePx);
}
