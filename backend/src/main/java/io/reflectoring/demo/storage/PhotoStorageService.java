package io.reflectoring.demo.storage;

/**
 * Where job photo bytes live. The API only ever sees an opaque storage key,
 * so the local-disk implementation can be swapped for object storage later.
 */
public interface PhotoStorageService {

    /** Stores the bytes under a generated key and returns that key. */
    String save(byte[] content, String extension);

    /** Reads the bytes for a key. */
    byte[] load(String storageKey);

    /** Removes the file for a key, if it exists. */
    void delete(String storageKey);
}
