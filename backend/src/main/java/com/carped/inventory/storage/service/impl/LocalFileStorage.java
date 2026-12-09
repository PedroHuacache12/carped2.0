package com.carped.inventory.storage.service.impl;

import com.carped.inventory.common.exception.NotFoundException;
import com.carped.inventory.storage.service.FileStorage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

@Service
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "app.storage.type", havingValue = "local", matchIfMissing = true)
public class LocalFileStorage implements FileStorage {
    private final Path root;

    public LocalFileStorage(@Value("${app.storage.path}") String root) { this.root = Path.of(root).toAbsolutePath().normalize(); }

    public void store(String key, byte[] content) {
        try {
            Path target = resolve(key);
            Files.createDirectories(target.getParent());
            Files.write(target, content);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    public byte[] read(String key) {
        try { return Files.readAllBytes(resolve(key)); }
        catch (java.nio.file.NoSuchFileException e) { throw new NotFoundException("Archivo no encontrado"); }
        catch (IOException e) { throw new UncheckedIOException(e); }
    }

    /** Evita salir de la carpeta raíz (path traversal) aunque la clave estuviera manipulada. */
    private Path resolve(String key) {
        Path p = root.resolve(key).normalize();
        if (!p.startsWith(root)) throw new IllegalArgumentException("Clave de archivo inválida");
        return p;
    }
}
