package com.triageiq.pii;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

class PiiVaultCleanupTest {
    @Test
    void removesExpiredVaultEntries() {
        PiiTokenVaultRepository repository = mock(PiiTokenVaultRepository.class);
        when(repository.deleteExpired(any())).thenReturn(2);

        new PiiVaultCleanup(repository).deleteExpiredTokens();

        verify(repository).deleteExpired(any());
    }
}
