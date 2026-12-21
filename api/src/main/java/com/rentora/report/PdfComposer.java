package com.rentora.report;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

/**
 * A small top-to-bottom layout engine on PDFBox: wrapped text, rules, boxes and images, with automatic
 * page breaks and a footer on every page. Uses the app's brand fonts (Inter and Fraunces), embedded as
 * subsets, which also cover the rupee sign.
 */
public final class PdfComposer implements AutoCloseable {

    public static final Color INK = new Color(0x16233A);
    public static final Color INK_SOFT = new Color(0x4B5568);
    public static final Color INK_FAINT = new Color(0x6F7787);
    public static final Color LINE = new Color(0xE4DDCF);
    public static final Color PARCHMENT = new Color(0xF1EDE3);
    public static final Color SAGE = new Color(0x4F6E59);
    public static final Color SAGE_SOFT = new Color(0xEEF3EC);
    public static final Color WARNING = new Color(0x85571A);
    public static final Color WARNING_SOFT = new Color(0xF7ECD6);
    public static final Color DANGER = new Color(0x9B3A2F);

    static final float MARGIN = 48;
    static final float PAGE_WIDTH = PDRectangle.A4.getWidth();
    static final float PAGE_HEIGHT = PDRectangle.A4.getHeight();
    static final float CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN;
    private static final float BOTTOM = MARGIN + 28; // leaves room for the footer

    private final PDDocument document = new PDDocument();
    public final PDFont regular;
    public final PDFont semibold;
    public final PDFont serif;
    private final Map<PDFont, Map<Integer, Boolean>> glyphCache = new HashMap<>();
    private PDPageContentStream stream;
    private float y;

    public PdfComposer(String title, String subject) {
        regular = load("/fonts/Inter-Regular.ttf");
        semibold = load("/fonts/Inter-SemiBold.ttf");
        serif = load("/fonts/Fraunces-Regular.ttf");
        PDDocumentInformation info = document.getDocumentInformation();
        info.setTitle(title);
        info.setSubject(subject);
        info.setCreator("Rentora");
        newPage();
    }

    private PDFont load(String resource) {
        try (InputStream in = PdfComposer.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("Missing font " + resource);
            }
            return PDType0Font.load(document, in, true);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public PDDocument document() {
        return document;
    }

    // ---- page flow ----

    public void newPage() {
        try {
            if (stream != null) {
                stream.close();
            }
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            stream = new PDPageContentStream(document, page);
            y = PAGE_HEIGHT - MARGIN;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Starts a new page if fewer than {@code height} points remain. */
    public void ensure(float height) {
        if (y - height < BOTTOM) {
            newPage();
        }
    }

    public void space(float points) {
        y -= points;
    }

    public float y() {
        return y;
    }

    // ---- building blocks shared by reports ----

    /** A serif heading with a rule under it. */
    public void sectionTitle(String title) {
        ensure(40);
        space(10);
        paragraph(title, serif, 15, INK);
        space(2);
        rule(LINE);
    }

    /** Label on the left, value on the right, one row each. */
    public void keyValues(java.util.Map<String, String> rows) {
        for (java.util.Map.Entry<String, String> row : rows.entrySet()) {
            ensure(16);
            float top = y;
            write(row.getKey(), regular, 9, INK_SOFT, MARGIN, top - 9);
            List<String> value = wrapLines(row.getValue(), semibold, 9, CONTENT_WIDTH - 172);
            for (int i = 0; i < value.size(); i++) {
                write(value.get(i), semibold, 9, INK, MARGIN + 172, top - 9 - i * 13);
            }
            space(15 + (value.size() - 1) * 13);
        }
        space(4);
    }

    /** A tinted box with bold text, for status messages. */
    public void banner(String text, Color background, Color color) {
        List<String> lines = wrapLines(text, semibold, 9, CONTENT_WIDTH - 24);
        float height = lines.size() * 13 + 14;
        ensure(height + 6);
        float top = y;
        rect(MARGIN, top, CONTENT_WIDTH, height, background);
        float baseline = top - 17;
        for (String line : lines) {
            write(line, semibold, 9, color, MARGIN + 12, baseline);
            baseline -= 13;
        }
        space(height + 6);
    }

    // ---- text ----

    /** Writes wrapped text at the current position and moves down. Returns the height used. */
    public float paragraph(String text, PDFont font, float size, Color color, float x, float width) {
        List<String> lines = wrapLines(text, font, size, width);
        float leading = size * 1.42f;
        float used = 0;
        for (String line : lines) {
            ensure(leading);
            write(line, font, size, color, x, y - size);
            y -= leading;
            used += leading;
        }
        return used;
    }

    public float paragraph(String text, PDFont font, float size, Color color) {
        return paragraph(text, font, size, color, MARGIN, CONTENT_WIDTH);
    }

    /** Writes a single line at an absolute position without moving the cursor. */
    public void write(String text, PDFont font, float size, Color color, float x, float baseline) {
        try {
            stream.beginText();
            stream.setFont(font, size);
            stream.setNonStrokingColor(color);
            stream.newLineAtOffset(x, baseline);
            stream.showText(printable(text, font));
            stream.endText();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public float width(String text, PDFont font, float size) {
        try {
            return font.getStringWidth(printable(text, font)) / 1000f * size;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public List<String> wrapLines(String text, PDFont font, float size, float width) {
        List<String> lines = new ArrayList<>();
        for (String paragraph : (text == null ? "" : text).split("\n", -1)) {
            StringBuilder line = new StringBuilder();
            for (String word : paragraph.split(" ")) {
                String candidate = line.isEmpty() ? word : line + " " + word;
                if (width(candidate, font, size) <= width) {
                    line.setLength(0);
                    line.append(candidate);
                    continue;
                }
                if (!line.isEmpty()) {
                    lines.add(line.toString());
                    line.setLength(0);
                }
                // A single word longer than the line (e.g. a hash) is split by characters.
                String rest = word;
                while (width(rest, font, size) > width) {
                    int cut = rest.length() - 1;
                    while (cut > 1 && width(rest.substring(0, cut), font, size) > width) {
                        cut--;
                    }
                    lines.add(rest.substring(0, cut));
                    rest = rest.substring(cut);
                }
                line.append(rest);
            }
            lines.add(line.toString());
        }
        return lines;
    }

    /** Replaces characters the font can't draw (e.g. emoji or scripts it doesn't cover) with "?". */
    String printable(String text, PDFont font) {
        Map<Integer, Boolean> cache = glyphCache.computeIfAbsent(font, f -> new HashMap<>());
        StringBuilder out = new StringBuilder();
        text.codePoints().forEach(cp -> {
            if (cp == '\t') {
                cp = ' ';
            }
            int codePoint = cp;
            boolean ok = cache.computeIfAbsent(codePoint, c -> {
                try {
                    font.encode(new String(Character.toChars(c)));
                    return true;
                } catch (IOException | IllegalArgumentException e) {
                    return false;
                }
            });
            out.append(ok ? new String(Character.toChars(codePoint)) : "?");
        });
        return out.toString();
    }

    // ---- shapes and images ----

    public void rule(Color color) {
        ensure(10);
        rect(MARGIN, y, CONTENT_WIDTH, 0.6f, color);
        y -= 10;
    }

    public void rect(float x, float top, float width, float height, Color fill) {
        try {
            stream.setNonStrokingColor(fill);
            stream.addRect(x, top - height, width, height);
            stream.fill();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public void strokeRect(float x, float top, float width, float height, Color color) {
        try {
            stream.setStrokingColor(color);
            stream.setLineWidth(0.6f);
            stream.addRect(x, top - height, width, height);
            stream.stroke();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public void image(PDImageXObject image, float x, float top, float width, float height) {
        try {
            stream.drawImage(image, x, top - height, width, height);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ---- finishing ----

    /** Adds "page n of N" and a footer line to every page, then serialises the document. */
    public byte[] finish(String footerLeft) {
        try {
            stream.close();
            int total = document.getNumberOfPages();
            for (int i = 0; i < total; i++) {
                PDPage page = document.getPage(i);
                try (PDPageContentStream footer =
                        new PDPageContentStream(document, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
                    PDPageContentStream previous = stream;
                    stream = footer;
                    rect(MARGIN, MARGIN + 16, CONTENT_WIDTH, 0.6f, LINE);
                    write(footerLeft, regular, 7.5f, INK_FAINT, MARGIN, MARGIN + 4);
                    String right = "Page " + (i + 1) + " of " + total;
                    write(right, regular, 7.5f, INK_FAINT, PAGE_WIDTH - MARGIN - width(right, regular, 7.5f), MARGIN + 4);
                    stream = previous;
                }
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void close() {
        try {
            document.close();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
