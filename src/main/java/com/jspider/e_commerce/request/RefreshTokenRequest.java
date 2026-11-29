package com.jspider.e_commerce.request;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Body of POST /auth/refresh and POST /auth/logout: {"refreshToken": "..."} */
@NoArgsConstructor
@Getter
@Setter
public class RefreshTokenRequest {

	private String refreshToken;

}
