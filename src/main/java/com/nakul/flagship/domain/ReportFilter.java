package com.nakul.flagship.domain;

import java.time.LocalDate;

/** The filters chosen on the report page. flagId and segmentId are null for "all". */
public record ReportFilter(int environmentId,
                           Integer flagId,
                           Integer segmentId,
                           LocalDate from,
                           LocalDate to) {}
