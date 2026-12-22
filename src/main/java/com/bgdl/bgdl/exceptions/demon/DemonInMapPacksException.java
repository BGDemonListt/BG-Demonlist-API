package com.bgdl.bgdl.exceptions.demon;

import com.bgdl.bgdl.exceptions.common.ApiException;
import java.util.List;
import org.springframework.http.HttpStatus;

public class DemonInMapPacksException extends ApiException {
    public DemonInMapPacksException(List<String> packNames) {
        super("Remove this level from the following map packs first: " + String.join(", ", packNames),
                HttpStatus.CONFLICT);
    }
}
