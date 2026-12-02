package edu.marketplace.domain;

/** Authentication fields are kept separate from the user data shown in the UI. */
public record UserCredential(
        long id,
        String name,
        String email,
        Role role,
        boolean active,
        String phone,
        String passwordHash
) {}
