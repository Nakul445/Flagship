package com.nakul.flagship.domain;

import java.time.OffsetDateTime;

/** A row of the flags table (the main table for Requirement 1). */
public record Flag(int id,
                   String key,
                   String name,
                   String description,
                   boolean defaultValue,
                   OffsetDateTime updatedAt) {}
