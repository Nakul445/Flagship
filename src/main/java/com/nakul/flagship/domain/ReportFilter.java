package com.nakul.flagship.domain;

import java.time.LocalDate;

public record ReportFilter(int environmentId,
                           Integer flagId,
                           Integer segmentId,
                           LocalDate from,
                           LocalDate to) {}
