package com.nakul.flagship.domain;

public record FlagState(int environmentId, boolean enabled, int rolloutPct) {}
