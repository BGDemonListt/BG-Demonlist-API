package com.bgdl.bgdl.models.entity;

import com.bgdl.bgdl.models.request.DemonRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DemonMetadataValidationTest {
    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private static final Validator VALIDATOR = FACTORY.getValidator();

    @AfterAll
    static void closeFactory() {
        FACTORY.close();
    }

    @Test
    void descriptionsAcceptEmptyAndPreserveWhitespaceButRejectNull() {
        DemonRequest request = new DemonRequest();
        Demon demon = new Demon();
        for (String description : new String[]{"", " ", "Description"}) {
            request.setDescription(description);
            demon.setDescription(description);
            assertTrue(VALIDATOR.validateProperty(request, "description").isEmpty());
            assertTrue(VALIDATOR.validateProperty(demon, "description").isEmpty());
        }
        request.setDescription(null);
        demon.setDescription(null);
        assertFalse(VALIDATOR.validateProperty(request, "description").isEmpty());
        assertFalse(VALIDATOR.validateProperty(demon, "description").isEmpty());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0, 123})
    void musicIdAcceptsUnknownOfficialZeroOrPositiveValue(Long musicId) {
        DemonRequest request = new DemonRequest();
        request.setMusicId(musicId);
        Demon demon = new Demon();
        demon.setMusicId(musicId);
        assertTrue(VALIDATOR.validateProperty(request, "musicId").isEmpty());
        assertTrue(VALIDATOR.validateProperty(demon, "musicId").isEmpty());
    }

    @Test
    void musicIdRejectsNegativeValues() {
        DemonRequest request = new DemonRequest();
        request.setMusicId(-1L);
        Demon demon = new Demon();
        demon.setMusicId(-1L);
        assertFalse(VALIDATOR.validateProperty(request, "musicId").isEmpty());
        assertFalse(VALIDATOR.validateProperty(demon, "musicId").isEmpty());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"https://example.com/song"})
    void musicUrlAcceptsUnknownOrProvidedValue(String musicUrl) {
        DemonRequest request = new DemonRequest();
        request.setMusicUrl(musicUrl);
        Demon demon = new Demon();
        demon.setMusicUrl(musicUrl);
        assertTrue(VALIDATOR.validateProperty(request, "musicUrl").isEmpty());
        assertTrue(VALIDATOR.validateProperty(demon, "musicUrl").isEmpty());
    }

    @Test
    void musicUrlRejectsBlankAndOverlongProvidedValues() {
        DemonRequest request = new DemonRequest();
        Demon demon = new Demon();
        for (String musicUrl : new String[]{"", " ", "\t\n", "x".repeat(256)}) {
            request.setMusicUrl(musicUrl);
            demon.setMusicUrl(musicUrl);
            assertFalse(VALIDATOR.validateProperty(request, "musicUrl").isEmpty());
            assertFalse(VALIDATOR.validateProperty(demon, "musicUrl").isEmpty());
        }
    }
}
