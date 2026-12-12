package com.nakul.flagship.domain;

/** A row of the environments table: development, staging, production. */
public record Environment(int id, String key, String name) {}
