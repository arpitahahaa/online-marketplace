package edu.marketplace.domain;

public record UserAccount(
        long id,
        String name,
        String email,
        Role role,
        boolean active,
        String phone
) {}
