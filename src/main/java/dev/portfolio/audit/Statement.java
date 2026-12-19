package dev.portfolio.audit;

import java.io.*;
import java.math.BigDecimal;
import java.nio.file.*;
import java.util.regex.Pattern;

final class Statement implements AutoCloseable {
    record Entry(String reference, String currency, BigDecimal amount) {}

    private static final Pattern ROW = Pattern.compile(
            "([A-Z0-9][A-Z0-9_-]{0,63}),([A-Z]{3}),(-?[0-9]{1,16}[.][0-9]{2})");
    // Reference, two commas, currency, sign, integer part and decimal fraction.
    private static final int MAX_LINE = 64 + 2 + 3 + 1 + 16 + 3;
    private final BufferedReader reader;
    private final Path path;
    private long line;
    private String previous;

    Statement(Path path) throws IOException {
        this.path = path;
        reader = Files.newBufferedReader(path);
    }

    Entry next() throws IOException {
        if (line == 0) {
            if (!"reference,currency,amount".equals(readRecord())) {
                throw invalid("expected reference,currency,amount");
            }
        }
        String raw = readRecord();
        if (raw == null) return null;
        var match = ROW.matcher(raw);
        if (!match.matches()) throw invalid("invalid reference, currency or decimal amount");
        String key = match.group(1);
        // The merge relies on strictly increasing keys to identify missing references.
        if (previous != null && previous.compareTo(key) >= 0) {
            throw invalid("duplicate or out-of-order reference");
        }
        previous = key;
        return new Entry(key, match.group(2), new BigDecimal(match.group(3)));
    }

    // Enforce the width limit while reading, even if the input has no line breaks.
    private String readRecord() throws IOException {
        line++;
        var row = new StringBuilder(MAX_LINE);
        int ch;
        while ((ch = reader.read()) != -1) {
            if (ch == '\n') return row.toString();
            if (ch == '\r') {
                // Consume LF in a CRLF pair, preserving the next record after a lone CR.
                reader.mark(1);
                if (reader.read() != '\n') reader.reset();
                return row.toString();
            }
            if (row.length() == MAX_LINE) throw invalid("record too long");
            row.append((char) ch);
        }
        return row.isEmpty() ? null : row.toString();
    }

    private IOException invalid(String reason) {
        return new IOException(path + ":" + line + ": " + reason);
    }

    public void close() throws IOException {
        reader.close();
    }
}
