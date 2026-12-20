package com.khaugully.persistence;

/** Port: the rest of the program depends on this interface, never on files. */
public interface DataStore {
    void save(PlatformData data);
    /** Returns empty data if nothing has been saved yet. Throws StorageException if the data is unreadable. */
    PlatformData load();
}
