package com.transport.service;

public interface GoogleTokenVerifier {

    GoogleUserInfo verify(String idToken);

    record GoogleUserInfo(
            String sub,
            String email,
            boolean emailVerified,
            String fullName,
            String pictureUrl
    ) {}
}
