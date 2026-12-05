package com.jobplatform.cv;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;

/** PDF through PDFBox, DOCX through Apache POI. Old .doc files and scanned PDFs are reported as unreadable. */
@Component
public class PdfDocxTextExtractor implements CvTextExtractor {

    static final int MAX_CHARS = 60_000;
    static final int MIN_CHARS = 40;

    @Override
    public String extract(byte[] data, String extension) throws UnreadableCvException {
        String text;
        try {
            switch (extension) {
                case "pdf" -> {
                    try (PDDocument doc = Loader.loadPDF(data)) {
                        if (doc.isEncrypted()) throw new UnreadableCvException("The PDF is password protected");
                        PDFTextStripper stripper = new PDFTextStripper();
                        stripper.setEndPage(20);
                        text = stripper.getText(doc);
                    }
                }
                case "docx" -> {
                    try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(data));
                         XWPFWordExtractor ex = new XWPFWordExtractor(doc)) {
                        text = ex.getText();
                    }
                }
                default -> throw new UnreadableCvException("This file type cannot be read automatically");
            }
        } catch (UnreadableCvException e) {
            throw e;
        } catch (Exception e) {
            throw new UnreadableCvException("The file could not be opened");
        }
        String clean = text == null ? "" : text.strip();
        if (clean.length() < MIN_CHARS) {
            throw new UnreadableCvException("No readable text found (it may be a scanned image)");
        }
        return clean.length() > MAX_CHARS ? clean.substring(0, MAX_CHARS) : clean;
    }
}
