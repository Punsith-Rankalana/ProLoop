package com.jobplatform.cv;

/** Reads the text of an uploaded CV file. */
public interface CvTextExtractor {

    /** Thrown when no usable text can be read (scanned image, encrypted, corrupt, unsupported type). */
    class UnreadableCvException extends Exception {
        public UnreadableCvException(String message) {
            super(message);
        }
    }

    /** @param extension "pdf", "docx" or "doc", lower case */
    String extract(byte[] data, String extension) throws UnreadableCvException;
}
