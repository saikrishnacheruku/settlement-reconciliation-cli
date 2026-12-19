package dev.portfolio.audit;

import java.io.*;
import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class AuditTest {
    @TempDir Path folder;
    private final ByteArrayOutputStream report = new ByteArrayOutputStream();
    private final ByteArrayOutputStream errors = new ByteArrayOutputStream();

    int run(String left, String right) throws IOException {
        String header = "reference,currency,amount\n";
        var a = Files.writeString(folder.resolve("a.csv"), header + left);
        var b = Files.writeString(folder.resolve("b.csv"), header + right);
        return Audit.run(new String[]{a.toString(), b.toString()},
                new PrintStream(report), new PrintStream(errors));
    }

    @Test
    void matchesRefundAndLargeDecimalExactly() throws IOException {
        String rows = "A,USD,-0.01\nB,INR,9999999999999999.99";
        assertEquals(0, run(rows, rows));
        assertEquals(1, report.toString().lines().count());
        assertEquals("matched=2 exceptions=0", errors.toString().strip());
    }

    @Test
    void handlesGapsAndBothKindsOfMismatch() throws IOException {
        assertEquals(1, run("A,USD,1.00\nC,USD,2.01\nD,USD,3.00",
                "B,USD,1.00\nC,USD,2.00\nD,EUR,3.00\nE,USD,0.00"));
        assertEquals("""
                reference,status,ledger_currency,ledger_amount,bank_currency,bank_amount
                A,MISSING_BANK,USD,1.00,,
                B,MISSING_LEDGER,,,USD,1.00
                C,AMOUNT,USD,2.01,USD,2.00
                D,CURRENCY,USD,3.00,EUR,3.00
                E,MISSING_LEDGER,,,USD,0.00
                """, report.toString().replace("\r", ""));
        assertEquals("matched=0 exceptions=5", errors.toString().strip());
    }

    @Test
    void rejectsDuplicatesWithLineNumber() throws IOException {
        assertEquals(2, run("A,USD,1.00\nA,USD,2.00", ""));
        assertTrue(errors.toString().contains("a.csv:3:"));
    }

    @Test
    void refusesUnsortedRows() throws IOException {
        assertEquals(2, run("", "Z,USD,1.00\nA,USD,2.00"));
    }

    @Test
    void boundsLinesBeforeParsing() throws IOException {
        assertEquals(2, run("X".repeat(100_000), ""));
        assertTrue(errors.toString().contains("a.csv:2: record too long"));
    }

    @Test
    void acceptsMaximumWidthAndWindowsLineEndings() throws IOException {
        String record = "A".repeat(64) + ",INR,-9999999999999999.99";
        assertEquals(0, run(record + "\r\nB,USD,1.00\r\n", record + "\nB,USD,1.00"));
        assertEquals("matched=2 exceptions=0", errors.toString().strip());
    }

    @Test
    void rejectsMissingHeaderAndIncorrectArguments() throws IOException {
        var file = Files.writeString(folder.resolve("bad.csv"), "A,USD,1.00");
        var out = new PrintStream(report);
        var err = new PrintStream(errors);
        assertEquals(2, Audit.run(new String[]{file.toString(), file.toString()}, out, err));
        assertTrue(errors.toString().contains("bad.csv:1:"));
        assertEquals(2, Audit.run(new String[0], out, err));
    }

    @Test
    void rejectsRounding() throws IOException {
        assertEquals(2, run("A,USD,1.001", ""));
    }
}
