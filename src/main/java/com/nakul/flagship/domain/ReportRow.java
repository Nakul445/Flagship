package com.nakul.flagship.domain;

import java.time.OffsetDateTime;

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
