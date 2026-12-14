package com.bgdl.bgdl.models.entity;

import com.bgdl.bgdl.models.request.RecordSubmissionRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecordSubmissionValidationTest {
    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private static final Validator VALIDATOR = FACTORY.getValidator();

    @AfterAll
    static void closeFactory() {
        FACTORY.close();
    }

    @Test
    void onlyLegacyRecordsMayOmitRawFootage() {
        RecordSubmission record = new RecordSubmission();
        assertFalse(VALIDATOR.validateProperty(record, "rawFootageValid").isEmpty());
        record.setLegacyImported(true);
        assertTrue(VALIDATOR.validateProperty(record, "rawFootageValid").isEmpty());
        record.setRawFootageUrl(" ");
        assertFalse(VALIDATOR.validateProperty(record, "rawFootageValid").isEmpty());
        record.setLegacyImported(false);
        record.setRawFootageUrl("https://example.com/raw");
        assertTrue(VALIDATOR.validateProperty(record, "rawFootageValid").isEmpty());
    }

    @Test
    void httpCreationStillRequiresRawFootageForBothCreationGroups() {
        RecordSubmissionRequest request = new RecordSubmissionRequest();
        assertFalse(VALIDATOR.validateProperty(request, "rawFootageUrl",
                RecordSubmissionRequest.Creation.class).isEmpty());
        assertFalse(VALIDATOR.validateProperty(request, "rawFootageUrl",
                RecordSubmissionRequest.AdminCreation.class).isEmpty());
        request.setRawFootageUrl("https://example.com/raw");
        assertTrue(VALIDATOR.validateProperty(request, "rawFootageUrl",
                RecordSubmissionRequest.Creation.class).isEmpty());
    }
}
