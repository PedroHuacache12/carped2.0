package com.carped.inventory.storage.service;

/** Abstracción del almacenamiento de archivos: hoy disco local, mañana un bucket S3-compatible sin tocar el resto. */
public interface FileStorage {
    void store(String key, byte[] content);
    byte[] read(String key);
}
