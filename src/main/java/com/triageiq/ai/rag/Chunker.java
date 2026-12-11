package com.triageiq.ai.rag;

import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class Chunker {
    private static final int TARGET_TOKENS = 600;
    private static final int OVERLAP_TOKENS = 60;

    public List<String> chunk(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        String[] words = text.trim().split("\\s+");
        if (words.length <= TARGET_TOKENS) {
            return List.of(String.join(" ", words));
        }

        List<String> chunks = new ArrayList<>();
        int start = 0;
        while (start < words.length) {
            int end = Math.min(words.length, start + TARGET_TOKENS);
            while (end < words.length && end - start < 500) {
                end++;
            }
            chunks.add(String.join(" ", copyOfRange(words, start, end)));
            if (end == words.length) {
                break;
            }
            start = Math.max(start + 1, end - OVERLAP_TOKENS);
        }
        return chunks;
    }

    private String[] copyOfRange(String[] source, int start, int end) {
        String[] result = new String[end - start];
        System.arraycopy(source, start, result, 0, result.length);
        return result;
    }
}
