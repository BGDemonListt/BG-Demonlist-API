package com.bgdl.bgdl.exceptions.mapPack;

import com.bgdl.bgdl.exceptions.common.ApiException;
import org.springframework.http.HttpStatus;

public class MapPackTierInUseException extends ApiException {
    public MapPackTierInUseException() {
        super("Choose a replacement tier for the packs currently assigned to this tier.", HttpStatus.CONFLICT);
    }
}
