package com.nakul.flagship.domain;

import java.time.OffsetDateTime;

/** One line of the report: a flag's current config in the environment plus its evaluation stats. */
public record ReportRow(int flagId,
                        String key,
                        String name,
                        boolean enabled,
                        int rolloutPct,
                        long total,
                        long enabledCount,
                        long distinctAccounts,
                        OffsetDateTime lastEvaluated) {

    /** Percentage of evaluations that returned true. 0 when there were none. */
    public double pctEnabled() {
        return total == 0 ? 0.0 : 100.0 * enabledCount / total;
    }
}
