package com.jobplatform.storage;

import java.io.IOException;
import java.nio.file.*;
import java.util.UUID;
import java.util.stream.Stream;

/** Files that must never be served by a static resource handler. Keys are relative ("cv/<name>"). */
public final class PrivateFileStore {

    private final Path root;

    public PrivateFileStore(Path root) {
        this.root = root.toAbsolutePath().normalize();
    }

    public Path root() {
        return root;
    }

    /** Stores bytes under a fresh random name and returns the key. Existing files are never overwritten. */
    public String store(byte[] data, String subDir, String ext) throws IOException {
        Path dir = root.resolve(subDir).normalize();
        Files.createDirectories(dir);
        String name = UUID.randomUUID() + (ext == null || ext.isEmpty() ? "" : "." + ext);
        Files.write(dir.resolve(name), data, StandardOpenOption.CREATE_NEW);
        return subDir + "/" + name;
    }

    /** Resolves a key to a file inside the root, or null when the key is invalid or escapes the root. */
    public Path resolve(String key) {
        if (!CvFileRules.isValidKey(key)) return null;
        Path p = root.resolve(key).normalize();
        return p.startsWith(root) ? p : null;
    }

    public boolean exists(String key) {
        Path p = resolve(key);
        return p != null && Files.isRegularFile(p);
    }

    /**
     * Moves one legacy public CV file into the private store. Returns the new key, or null when the name is unsafe
     * or the file exists in neither place. Safe to run repeatedly.
     */
    public String adoptLegacyCv(Path publicCvDir, String filename) throws IOException {
        String key = "cv/" + filename;
        if (!CvFileRules.isValidKey(key)) return null;
        Path target = resolve(key);
        Path source = publicCvDir.resolve(filename).normalize();
        if (!source.startsWith(publicCvDir.toAbsolutePath().normalize()) || !Files.isRegularFile(source)) {
            return Files.isRegularFile(target) ? key : null;
        }
        Files.createDirectories(target.getParent());
        if (Files.exists(target)) {
            if (Files.size(target) == Files.size(source)) {
                Files.delete(source);
                return key;
            }
            Files.move(source, target.resolveSibling(filename + ".legacy-" + System.nanoTime()));
            return key;
        }
        Files.move(source, target);
        return key;
    }

    /** Moves every remaining file in the public cv directory (e.g. replaced CVs) into the private store. */
    public int sweepLegacyCvDir(Path publicCvDir) throws IOException {
        if (!Files.isDirectory(publicCvDir)) return 0;
        int moved = 0;
        try (Stream<Path> files = Files.list(publicCvDir)) {
            for (Path f : (Iterable<Path>) files::iterator) {
                if (!Files.isRegularFile(f)) continue;
                Path target = root.resolve("cv").resolve(f.getFileName().toString());
                Files.createDirectories(target.getParent());
                if (Files.exists(target)) {
                    target = target.resolveSibling(f.getFileName() + ".legacy-" + System.nanoTime());
                }
                Files.move(f, target);
                moved++;
            }
        }
        return moved;
    }
}
