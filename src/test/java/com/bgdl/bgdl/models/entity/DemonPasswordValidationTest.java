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

class DemonPasswordValidationTest {
    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private static final Validator VALIDATOR = FACTORY.getValidator();

    @AfterAll
    static void closeFactory() {
        FACTORY.close();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"123456", "copyable"})
    void levelPasswordAcceptsUnknownOrProvidedValue(String password) {
        DemonRequest request = new DemonRequest();
        request.setLevelPassword(password);
        Demon demon = new Demon();
        demon.setLevelPassword(password);
        assertTrue(VALIDATOR.validateProperty(request, "levelPassword").isEmpty());
        assertTrue(VALIDATOR.validateProperty(demon, "levelPassword").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t\n", "\u2003"})
    void optionalPasswordRejectsBlankProvidedValues(String password) {
        DemonRequest request = new DemonRequest();
        request.setLevelPassword(password);
        Demon demon = new Demon();
        demon.setLevelPassword(password);
        assertFalse(VALIDATOR.validateProperty(request, "levelPassword").isEmpty());
        assertFalse(VALIDATOR.validateProperty(demon, "levelPassword").isEmpty());
    }

    @Test
    void levelPasswordStillEnforcesDatabaseLength() {
        DemonRequest request = new DemonRequest();
        request.setLevelPassword("x".repeat(256));
        assertFalse(VALIDATOR.validateProperty(request, "levelPassword").isEmpty());
    }
}
