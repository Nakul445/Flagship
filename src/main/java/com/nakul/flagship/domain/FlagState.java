package com.nakul.flagship.domain;

/** A row of flag_states: whether a flag is on in one environment, and its rollout %. */
public record FlagState(int environmentId, boolean enabled, int rolloutPct) {}
