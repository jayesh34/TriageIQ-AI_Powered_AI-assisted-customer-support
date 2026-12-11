package com.triageiq.ai.rag;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ChunkerTest {
    private final Chunker chunker = new Chunker();

    @Test
    void singleShortDocumentRemainsOneChunk() {
        assertThat(chunker.chunk("Password reset instructions")).hasSize(1);
    }

    @Test
    void largeDocumentUses700TokenChunksWith70TokenOverlap() {
        String text = IntStream.range(0, 1600)
                .mapToObj(i -> "word" + i)
                .collect(Collectors.joining(" "));

        List<String> chunks = chunker.chunk(text);

        assertThat(chunks).hasSizeGreaterThanOrEqualTo(3);
        for (String chunk : chunks) {
            int tokens = chunk.split("\\s+").length;
            assertThat(tokens).isBetween(500, 800);
        }
        assertThat(chunker.chunk(text).get(1).split("\\s+")[0])
                .isEqualTo("word540");
    }

    @Test
    void blankDocumentProducesNoChunks() {
        assertThat(chunker.chunk("")).isEmpty();
        assertThat(chunker.chunk("   ")).isEmpty();
        assertThat(chunker.chunk(null)).isEmpty();
    }
}
