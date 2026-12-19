package dev.portfolio.audit;

import java.io.*;
import java.nio.file.*;

public final class Audit {
    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err));
    }

    /** Keep stdout machine-readable. Exit 1 means differences, while 2 invalidates the report. */
    static int run(String[] args, PrintStream out, PrintStream err) {
        if (args.length != 2) {
            err.println("Usage: java -jar settlement-audit-1.0.0.jar ledger.csv bank.csv");
            return 2;
        }
        try (var ledger = new Statement(Path.of(args[0]));
             var bank = new Statement(Path.of(args[1]))) {
            var summary = Reconciler.compare(ledger, bank, out);
            err.printf("matched=%d exceptions=%d%n", summary.matched(), summary.exceptions());
            return summary.exceptions() == 0 ? 0 : 1;
        } catch (IOException | InvalidPathException failure) {
            err.println("Discard partial report. " + failure.getMessage());
            return 2;
        }
    }
}
