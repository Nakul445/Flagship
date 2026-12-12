package com.nakul.flagship.domain;

/** Totals across every flag that matches the filters. */
public record ReportSummary(long total, long enabledCount, long distinctAccounts) {

    public double pctEnabled() {
        return total == 0 ? 0.0 : 100.0 * enabledCount / total;
    }
}
