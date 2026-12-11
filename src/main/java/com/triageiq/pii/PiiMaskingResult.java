package com.triageiq.pii;

import java.util.Map;

public record PiiMaskingResult(String maskedText, Map<PiiType, Integer> tokenCounts) {}
