package com.rentora.storage;

import java.io.InputStream;

/** Stores photo bytes under an opaque key. Implementations must never overwrite an existing key. */
public interface PhotoStorage {

    void put(String key, byte[] bytes, String contentType);

    /** Opens the stored bytes. Throws {@link StoredObjectNotFoundException} if the key doesn't exist. */
    InputStream open(String key);

    void delete(String key);

    class StoredObjectNotFoundException extends RuntimeException {
        public StoredObjectNotFoundException(String key) {
            super("No stored object for key " + key);
        }
    }
}
