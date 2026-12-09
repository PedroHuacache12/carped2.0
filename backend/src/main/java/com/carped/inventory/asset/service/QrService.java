package com.carped.inventory.asset.service;

import com.google.zxing.common.BitMatrix;
import java.util.UUID;

public interface QrService {
    /** URL permanente que codifica el QR: solo el UUID público del activo, sin datos personales. */
    String urlFor(UUID publicId);
    BitMatrix matrix(UUID publicId);
    byte[] png(UUID publicId, int sizePx);
}
