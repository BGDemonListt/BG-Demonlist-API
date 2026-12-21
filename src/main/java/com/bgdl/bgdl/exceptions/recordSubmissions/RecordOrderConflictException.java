package com.bgdl.bgdl.exceptions.recordSubmissions;

import com.bgdl.bgdl.exceptions.common.ApiException;
import org.springframework.http.HttpStatus;

public class RecordOrderConflictException extends ApiException {
    public RecordOrderConflictException() {
        super("The record list has changed. Reload the order before saving.", HttpStatus.CONFLICT);
    }
}
