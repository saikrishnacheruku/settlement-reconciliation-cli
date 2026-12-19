# Settlement audit CLI

Compare an internal ledger with a bank export by transaction reference. The CLI streams a CSV of exceptions to standard output and prints counts to standard error. It leaves both input files unchanged.

This AI-assisted portfolio demo explores streaming reconciliation and decimal arithmetic as a learning exercise.

## Run locally

The project targets Java 21 and was tested with JDK 25 and Maven 3.9.12. From the project root in PowerShell, run the commands below. The offline build requires cached Maven plugins and dependencies. For a first build with an empty cache and network access, omit `-o`.

```powershell
mvn -o clean verify
java -jar target/settlement-audit-1.0.0.jar examples/ledger.csv examples/bank.csv
$LASTEXITCODE
```

The two example files contain synthetic records. The example intentionally exits with code 1. A01 matches, A02 differs by five paise, A03 appears only at the bank, A04 appears only in the ledger and A05 has conflicting currencies.

```text
reference,status,ledger_currency,ledger_amount,bank_currency,bank_amount
A02,AMOUNT,INR,47.25,INR,47.20
A03,MISSING_LEDGER,,,INR,25.00
A04,MISSING_BANK,USD,-5.00,,
A05,CURRENCY,USD,4.00,EUR,4.00
```

The summary reads `matched=1 exceptions=4`. For a clean comparison pass `examples/ledger.csv` as both arguments.

| Exit | Meaning | Consumer action |
| --- | --- | --- |
| 0 | All rows agree | Accept the header-only report |
| 1 | Differences found | Review the exceptions |
| 2 | Usage, input or I/O error | Discard any partial report and correct the input |

## Input contract

Use UTF-8 without a byte order mark. Supply the exact header `reference,currency,amount` and one unquoted record per line. Each reference starts with an uppercase ASCII letter or digit and can contain uppercase letters, digits, underscores and hyphens up to 64 characters total. Sort each file strictly by reference in ASCII order, so A10 precedes A2. Duplicate references fail validation.

Currency is three uppercase letters. Amounts have one to sixteen integer digits, a decimal point and two fraction digits. A leading minus is allowed for refunds. Blank records, spaces and thousands separators are invalid.

## Architecture

`Audit` handles paths, streams and exit codes. `Statement` reads and validates one row at a time, tracking the previous key and source line. `Reconciler` performs a full outer merge. It advances the smaller key, or both cursors for equal keys. Currency differences take precedence over amount differences. Decimal comparison uses `BigDecimal`.

The executable uses only the JDK at runtime. The Spring Boot parent manages Maven plugins and JUnit versions. Run `mvn -o test` for temporary-file tests covering exact decimals, refunds, gaps, currency and amount mismatches, invalid precision, duplicates, sort order, malformed headers, record width and Windows line endings.

## Trade-offs and limits

The merge requires sorted files with one settlement per reference. It does no currency conversion, tolerance matching or split-payment aggregation. Currency codes are checked for shape only. Use synthetic examples. Reports contain the original references and amounts, and errors can include local file paths. Output can start before a late validation error. Automation should stage the report and retain it only after exit 0 or 1.

## Interview walkthrough

After comparing A02, the bank cursor points to A03 and the ledger cursor points to A04. Because the ledger is sorted, A03 cannot appear later. The merge emits `MISSING_LEDGER` and advances only the bank cursor.

**Why parse amounts directly into BigDecimal?** The decimal text preserves the exact value without a binary floating-point conversion. The parser requires two fractional digits, and `compareTo` checks numeric equality only after the currencies agree.

**What is the cost?** For bounded row sizes the merge takes O(n + m) time and constant working space relative to row count. The reader rejects records longer than 89 characters as it reads, before allocating a full line.

**Why reject duplicate keys?** A one-to-one comparison could pair unrelated rows silently. Supporting duplicates requires a business rule for aggregation or a more specific key.

**What if the input is unsorted?** Sort bounded chunks to disk and merge them before comparison, or use a database staging table with a unique index.
