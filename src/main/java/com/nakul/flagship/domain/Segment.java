package com.nakul.flagship.domain;

/** A row of the segments table, plus how many accounts belong to it. */
public record Segment(int id, String key, String name, int memberCount) {}
