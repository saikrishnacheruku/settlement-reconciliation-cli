package dev.portfolio.audit;

import java.io.*;
import dev.portfolio.audit.Statement.Entry;

final class Reconciler {
    record Summary(long matched, long exceptions) {}

    /** Full outer merge with one current row per input. Only discrepancies go to the CSV. */
    static Summary compare(Statement ledger, Statement bank, PrintStream out) throws IOException {
        long matched = 0;
        long exceptions = 0;
        out.println("reference,status,ledger_currency,ledger_amount,bank_currency,bank_amount");
        Entry left = ledger.next();
        Entry right = bank.next();
        while (left != null || right != null) {
            // Advance only the smaller key, or both cursors when keys coincide.
            int order = left == null ? 1 : right == null ? -1
                    : left.reference().compareTo(right.reference());
            if (order < 0) {
                out.println(left.reference() + ",MISSING_BANK," + fields(left) + ",,");
            } else if (order > 0) {
                out.println(right.reference() + ",MISSING_LEDGER,,," + fields(right));
            } else if (!left.currency().equals(right.currency())) {
                report(out, "CURRENCY", left, right);
            } else if (left.amount().compareTo(right.amount()) != 0) {
                report(out, "AMOUNT", left, right);
            } else {
                matched++;
                left = ledger.next();
                right = bank.next();
                continue;
            }
            exceptions++;
            if (order <= 0) left = ledger.next();
            if (order >= 0) right = bank.next();
        }
        // PrintStream records write failures internally. A truncated report must fail the run.
        if (out.checkError()) throw new IOException("Cannot write report");
        return new Summary(matched, exceptions);
    }

    private static void report(PrintStream out, String status, Entry left, Entry right) {
        out.println(left.reference() + "," + status + "," + fields(left) + "," + fields(right));
    }

    private static String fields(Entry entry) {
        return entry.currency() + "," + entry.amount().toPlainString();
    }
}
