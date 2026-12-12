package com.nakul.flagship.domain;

import java.time.OffsetDateTime;

public record Flag(int id,
                   String key,
                   String name,
                   String description,
                   boolean defaultValue,
                   OffsetDateTime updatedAt) {}
