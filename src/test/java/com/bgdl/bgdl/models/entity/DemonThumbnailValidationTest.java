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

class DemonThumbnailValidationTest {
    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private static final Validator VALIDATOR = FACTORY.getValidator();

    @AfterAll
    static void closeFactory() {
        FACTORY.close();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"https://example.com/image.png", "http://example.com/image.webp?size=large"})
    void optionalThumbnailAcceptsHttpUrls(String url) {
        DemonRequest request = new DemonRequest();
        request.setOverrideThumbnail(url);
        assertTrue(VALIDATOR.validateProperty(request, "overrideThumbnail").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "image.png", "javascript:alert(1)", "ftp://example.com/image.png",
            "https://", "https://example.com/a b.png", "https://user:password@example.com/image.png",
            "https://example.com:99999/image.png"})
    void thumbnailRejectsMalformedOrUnsupportedUrls(String url) {
        DemonRequest request = new DemonRequest();
        request.setOverrideThumbnail(url);
        assertFalse(VALIDATOR.validateProperty(request, "overrideThumbnail").isEmpty());
    }

    @Test
    void enabledOverrideRequiresUrlInRequestAndEntityAndEnforcesLength() {
        DemonRequest request = new DemonRequest();
        request.setDescription("");
        assertTrue(VALIDATOR.validateProperty(request, "thumbnailOverrideValid").isEmpty());
        request.setOverrideThumbnailEnabled(true);
        assertFalse(VALIDATOR.validateProperty(request, "thumbnailOverrideValid").isEmpty());
        request.setOverrideThumbnail("https://example.com/" + "x".repeat(2048));
        assertFalse(VALIDATOR.validateProperty(request, "overrideThumbnail").isEmpty());
        request.setOverrideThumbnail("https://example.com/image.png");
        assertTrue(VALIDATOR.validate(request).isEmpty());

        Demon demon = new Demon();
        demon.setOverrideThumbnailEnabled(true);
        assertFalse(VALIDATOR.validateProperty(demon, "thumbnailOverrideValid").isEmpty());
        demon.setOverrideThumbnail("https://example.com/image.png");
        assertTrue(VALIDATOR.validateProperty(demon, "thumbnailOverrideValid").isEmpty());
    }
}
