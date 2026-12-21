package com.bgdl.bgdl.models.dto.auth;

import com.bgdl.bgdl.enums.Provider;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class OAuth2UserInfoDTO {
    private String sub;
    private String name;
    @JsonProperty("given_name")
    private String givenName;
    private String picture;
    private String email;
    @JsonProperty("email_verified")
    private boolean emailVerified;
    @JsonProperty("hd")
    private String hostedDomain;
    private String locale;
    private Provider provider = Provider.LOCAL;
}
