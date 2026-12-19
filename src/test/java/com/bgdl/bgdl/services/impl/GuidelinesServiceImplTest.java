package com.bgdl.bgdl.services.impl;

import com.bgdl.bgdl.exceptions.common.NoSuchElementException;
import com.bgdl.bgdl.models.entity.Guidelines;
import com.bgdl.bgdl.models.request.GuidelinesRequest;
import com.bgdl.bgdl.repositories.GuidelinesRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GuidelinesServiceImplTest {
    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Mock private GuidelinesRepository repository;
    @InjectMocks private GuidelinesServiceImpl service;

    @Test
    void readsStoredMarkdownAndTimestampWithoutRewritingFormatting() {
        Guidelines guidelines = storedGuidelines();
        when(repository.findByIdAndDeletedAtIsNull(ID)).thenReturn(Optional.of(guidelines));

        var response = service.get();

        assertEquals(guidelines.getMarkdownBg(), response.markdownBg());
        assertEquals(guidelines.getMarkdownEn(), response.markdownEn());
        assertEquals(guidelines.getUpdatedAt(), response.updatedAt());
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void replacesBothTranslationsInTheSameRowAndReturnsFlushedTimestamp() {
        Guidelines guidelines = storedGuidelines();
        LocalDateTime updatedAt = guidelines.getUpdatedAt().plusHours(1);
        when(repository.findByIdAndDeletedAtIsNull(ID)).thenReturn(Optional.of(guidelines));
        when(repository.saveAndFlush(guidelines)).thenAnswer(invocation -> {
            guidelines.setUpdatedAt(updatedAt);
            return guidelines;
        });
        GuidelinesRequest request = new GuidelinesRequest("# BG\n\n  - item  \n", "# EN\n\n```\n code\n```\n");

        var response = service.update(request);

        assertEquals(request.markdownBg(), guidelines.getMarkdownBg());
        assertEquals(request.markdownEn(), guidelines.getMarkdownEn());
        assertEquals(request.markdownBg(), response.markdownBg());
        assertEquals(request.markdownEn(), response.markdownEn());
        assertEquals(updatedAt, response.updatedAt());
        assertEquals(ID, guidelines.getId());
        verify(repository).saveAndFlush(guidelines);
    }

    @Test
    void missingOrDeletedGuidelinesReturnNotFoundInsteadOfCreatingFallbackContent() {
        when(repository.findByIdAndDeletedAtIsNull(ID)).thenReturn(Optional.empty());

        assertThrows(NoSuchElementException.class, service::get);
        assertThrows(NoSuchElementException.class, () -> service.update(new GuidelinesRequest("# BG", "# EN")));
        verify(repository, never()).saveAndFlush(any());
    }

    private Guidelines storedGuidelines() {
        Guidelines guidelines = new Guidelines();
        guidelines.setId(ID);
        guidelines.setMarkdownBg("# BG\n\n- Original  \n");
        guidelines.setMarkdownEn("# EN\n\n- Original  \n");
        guidelines.setUpdatedAt(LocalDateTime.of(2026, 12, 19, 12, 0));
        return guidelines;
    }
}
