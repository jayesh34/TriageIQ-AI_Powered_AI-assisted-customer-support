package com.triageiq.pii;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class PiiDetector {
    private static final Pattern EMAIL = Pattern.compile(
            "(?<![A-Za-z0-9._%+-])[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}(?![A-Za-z0-9])");
    private static final Pattern PAN = Pattern.compile(
            "(?<![A-Z])[A-Z]{5}[0-9]{4}[A-Z](?![A-Z0-9])");
    private static final Pattern PHONE = Pattern.compile(
            "(?<!\\d)(?:\\+91[-\\s]?)?[6-9]\\d{9}(?!\\d)");
    private static final Pattern DIGITS = Pattern.compile(
            "(?<!\\d)\\d{12,19}(?!\\d)");

    private static final int[][] VERHOEFF = {
            {0, 1, 2, 3, 4, 5, 6, 7, 8, 9},
            {1, 2, 3, 4, 0, 6, 7, 8, 9, 5},
            {2, 3, 4, 5, 9, 7, 8, 6, 0, 1},
            {3, 4, 5, 6, 7, 0, 1, 2, 9, 8},
            {4, 5, 9, 8, 7, 6, 0, 1, 3, 2},
            {5, 6, 7, 0, 9, 8, 2, 3, 4, 1},
            {6, 7, 8, 9, 1, 2, 5, 0, 4, 3},
            {7, 8, 6, 1, 2, 3, 4, 9, 5, 0},
            {8, 9, 0, 2, 3, 4, 1, 8, 7, 6},
            {9, 0, 1, 5, 8, 2, 3, 6, 7, 4}
    };
    private static final int[][] VERHOEFF_PERM = {
            {0, 1, 2, 3, 4, 5, 6, 7, 8, 9},
            {1, 5, 7, 6, 2, 8, 3, 0, 9, 4},
            {5, 8, 0, 3, 7, 9, 6, 1, 4, 2},
            {8, 9, 1, 6, 0, 4, 3, 5, 2, 7},
            {9, 4, 5, 3, 1, 2, 6, 8, 7, 0},
            {4, 2, 8, 6, 5, 7, 3, 9, 0, 1},
            {2, 7, 9, 3, 8, 0, 6, 4, 1, 5},
            {7, 0, 4, 6, 9, 1, 3, 2, 5, 8}
    };
    private static final int[] VERHOEFF_INVERSE = {0, 4, 3, 2, 1, 5, 6, 7, 8, 9};

    public List<PiiMatch> detect(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        List<PiiMatch> matches = new ArrayList<>();
        addMatches(matches, text, EMAIL, PiiType.EMAIL);
        addMatches(matches, text, PAN, PiiType.PAN);
        addMatches(matches, text, PHONE, PiiType.PHONE);

        Matcher digits = DIGITS.matcher(text);
        while (digits.find()) {
            String value = digits.group();
            if (value.length() == 12 && isValidAadhaar(value)) {
                matches.add(new PiiMatch(digits.start(), digits.end(), PiiType.AADHAAR, value));
            } else if (value.length() >= 13 && value.length() <= 19 && isValidLuhn(value)) {
                matches.add(new PiiMatch(digits.start(), digits.end(), PiiType.CARD, value));
            }
        }
        return resolveOverlaps(matches);
    }

    private void addMatches(List<PiiMatch> matches, String text, Pattern pattern, PiiType type) {
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            matches.add(new PiiMatch(matcher.start(), matcher.end(), type, matcher.group()));
        }
    }

    private List<PiiMatch> resolveOverlaps(List<PiiMatch> matches) {
        return matches.stream()
                .sorted(Comparator
                        .comparingInt(PiiMatch::start)
                        .thenComparingInt(PiiMatch::end)
                        .reversed())
                .reduce(new ArrayList<PiiMatch>(), (accepted, candidate) -> {
                    boolean overlaps = accepted.stream().anyMatch(existing ->
                            candidate.start() < existing.end() && candidate.end() > existing.start());
                    if (!overlaps) {
                        accepted.add(candidate);
                    }
                    return accepted;
                }, (left, right) -> left)
                .stream()
                .sorted(Comparator.comparingInt(PiiMatch::start))
                .toList();
    }

    public boolean isValidAadhaar(String aadhaar) {
        if (aadhaar == null || !aadhaar.matches("\\d{12}")) {
            return false;
        }
        int checksum = 0;
        for (int i = 0; i < aadhaar.length(); i++) {
            int digit = aadhaar.charAt(aadhaar.length() - 1 - i) - '0';
            int j = i;
            checksum = VERHOEFF[checksum][VERHOEFF_PERM[j % 8][digit]];
        }
        return checksum == 0;
    }

    public boolean isValidLuhn(String cardNumber) {
        if (cardNumber == null || !cardNumber.matches("\\d{13,19}")) {
            return false;
        }
        int sum = 0;
        boolean doubleDigit = false;
        for (int i = cardNumber.length() - 1; i >= 0; i--) {
            int digit = cardNumber.charAt(i) - '0';
            if (doubleDigit) {
                digit *= 2;
                if (digit > 9) {
                    digit -= 9;
                }
            }
            sum += digit;
            doubleDigit = !doubleDigit;
        }
        return sum % 10 == 0;
    }
}
