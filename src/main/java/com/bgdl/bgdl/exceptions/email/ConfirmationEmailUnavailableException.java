package com.bgdl.bgdl.exceptions.email;

import com.bgdl.bgdl.exceptions.common.ApiException;
import org.springframework.http.HttpStatus;

public class ConfirmationEmailUnavailableException extends ApiException {
    public ConfirmationEmailUnavailableException() {
        super("Could not send the confirmation email. Please try again.",
                HttpStatus.SERVICE_UNAVAILABLE);
    }
}
