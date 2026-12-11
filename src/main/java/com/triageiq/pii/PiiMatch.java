package com.triageiq.pii;

public record PiiMatch(int start, int end, PiiType type, String value) {}
