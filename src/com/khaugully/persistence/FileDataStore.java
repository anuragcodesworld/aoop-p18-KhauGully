package com.khaugully.persistence;

import com.khaugully.failure.StorageException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

/**
 * ADAPTER from the DataStore port to a text file. Crash-safe save: write a temp file, then
 * atomically move it over the real one, so a crash mid-save leaves the previous file intact.
 */
public final class FileDataStore implements DataStore {
    private final Path file;

    public FileDataStore(Path file) { this.file = file; }

    @Override public synchronized void save(PlatformData data) {
        try {
            Path dir = file.toAbsolutePath().getParent();
            Files.createDirectories(dir);
            Path tmp = dir.resolve(file.getFileName() + ".tmp");
            Files.write(tmp, PlatformCodec.encode(data), StandardCharsets.UTF_8);   // try-with-resources inside
            try {
                Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new StorageException("Could not save data to " + file, e);
        }
    }

    @Override public synchronized PlatformData load() {
        if (Files.notExists(file)) return new PlatformData();
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            return PlatformCodec.decode(lines);
        } catch (IOException e) {
            throw new StorageException("Could not read " + file, e);
        }
    }
}
