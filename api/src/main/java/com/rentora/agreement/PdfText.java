package com.rentora.agreement;

import com.rentora.common.web.ApiException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.http.HttpStatus;

/** Reads the text of an uploaded agreement PDF, page by page, refusing files that can't be read reliably. */
final class PdfText {

    static final int MAX_BYTES = 10 * 1024 * 1024;
    static final int MAX_PAGES = 60;
    static final int MAX_CHARS = 150_000;
    /** Fewer readable characters than this per page means the PDF is probably a scan. */
    static final int MIN_CHARS_PER_PAGE = 100;

    private PdfText() {}

    static List<String> pages(byte[] bytes) {
        if (bytes.length == 0 || bytes.length > MAX_BYTES) {
            throw invalid("The PDF must be under 10 MB.");
        }
        if (bytes.length < 5 || !new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-")) {
            throw invalid("That file isn't a PDF.");
        }
        try (PDDocument pdf = Loader.loadPDF(bytes)) {
            if (pdf.isEncrypted()) {
                throw invalid("This PDF is password-protected. Remove the password, or paste the agreement's text instead.");
            }
            int count = pdf.getNumberOfPages();
            if (count == 0 || count > MAX_PAGES) {
                throw invalid("The agreement must have between 1 and " + MAX_PAGES + " pages.");
            }
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            List<String> pages = new ArrayList<>();
            int chars = 0;
            for (int p = 1; p <= count; p++) {
                stripper.setStartPage(p);
                stripper.setEndPage(p);
                String text = stripper.getText(pdf).replace('\u00A0', ' ').replaceAll("[\\p{Cntrl}&&[^\\n\\t]]", "");
                chars += text.strip().length();
                pages.add(text);
            }
            if (chars < MIN_CHARS_PER_PAGE * count) {
                throw invalid("This PDF looks like a scan, so its text can't be read. Paste the agreement's text instead.");
            }
            if (chars > MAX_CHARS) {
                throw invalid("This agreement is too long to explain (over " + MAX_CHARS / 1000 + ",000 characters).");
            }
            return pages;
        } catch (IOException e) {
            throw invalid("This PDF couldn't be read. It may be damaged.");
        }
    }

    static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "Unreadable agreement", message);
    }
}
