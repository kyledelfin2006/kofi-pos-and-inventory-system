package com.kofi.pos.data; // Persistence layer: the only package that knows how data is stored.

import com.kofi.pos.model.Product; // Record returned by defaultProducts.

import java.io.IOException; // Thrown when storage cannot be read or written.
import java.nio.file.Path;  // Backup file location.
import java.util.List;      // Generic list interface.

/** Persistence boundary used by the POS business service (the "port" in ports-and-adapters). */
public interface PosRepository {
    /** Reads the whole store (creating it from the default data on first run). */
    StoreData load() throws IOException;

    /** Writes a full snapshot of the store back to storage. */
    void save(StoreData data) throws IOException;

    /**
     * Throws away the current stored data, restores the packaged default data,
     * and returns the freshly restored snapshot.
     */
    StoreData resetToDefaults() throws IOException;

    /** The packaged default products (their starting stock included), without changing the stored data. */
    List<Product> defaultProducts() throws IOException;

    /** Copies the stored data to {@code target}, replacing an existing file there. */
    void backup(Path target) throws IOException;

    /**
     * Replaces the stored data with the backup at {@code source} and returns it. A rejected backup
     * leaves the current data untouched.
     */
    StoreData restore(Path source) throws IOException;
}
