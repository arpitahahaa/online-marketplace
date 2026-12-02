package edu.marketplace.service;

import edu.marketplace.dao.UserRepository;
import edu.marketplace.domain.Role;
import edu.marketplace.domain.UserAccount;
import edu.marketplace.domain.UserCredential;
import edu.marketplace.security.PasswordHasher;

import java.sql.SQLException;
import java.util.Locale;
import java.util.Optional;

public class AuthService {
    private final UserRepository users;

    public AuthService(UserRepository users) {
        this.users = users;
    }

    /** Public registration only creates buyer accounts; staff roles are provisioned by an admin. */
    public UserAccount registerBuyer(String name, String email, char[] password) throws SQLException {
        String cleanName = name == null ? "" : name.trim();
        String cleanEmail = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        if (cleanName.length() < 2 || cleanName.length() > 120) {
            throw new IllegalArgumentException("Name must be between 2 and 120 characters.");
        }
        if (!cleanEmail.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new IllegalArgumentException("Enter a valid email address.");
        }
        if (password == null || password.length < 8 || password.length > 128) {
            throw new IllegalArgumentException("Password must be between 8 and 128 characters.");
        }
        long id = users.create(cleanName, cleanEmail, PasswordHasher.hash(password), Role.BUYER);
        return new UserAccount(id, cleanName, cleanEmail, Role.BUYER, true, null);
    }

    public Optional<UserAccount> authenticate(String email, char[] password) throws SQLException {
        if (email == null || password == null) return Optional.empty();
        Optional<UserCredential> found = users.findCredentialByEmail(email.trim().toLowerCase(Locale.ROOT));
        if (found.isEmpty()) return Optional.empty();
        UserCredential credential = found.get();
        if (!credential.active() || !PasswordHasher.verify(password, credential.passwordHash())) {
            return Optional.empty();
        }
        return Optional.of(new UserAccount(credential.id(), credential.name(), credential.email(),
                credential.role(), credential.active(), credential.phone()));
    }

    public void updateBuyerProfile(long buyerId, String name, String phone) throws SQLException {
        String cleanName = name == null ? "" : name.trim();
        String cleanPhone = phone == null ? "" : phone.trim();
        if (cleanName.length() < 2 || cleanName.length() > 120) {
            throw new IllegalArgumentException("Name must be between 2 and 120 characters.");
        }
        if (cleanPhone.length() > 40) throw new IllegalArgumentException("Phone must be at most 40 characters.");
        users.updateBuyerProfile(buyerId, cleanName, cleanPhone);
    }

    public UserAccount provisionAccount(String name, String email, char[] password, Role role) throws SQLException {
        String cleanName = name == null ? "" : name.trim();
        String cleanEmail = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        if (role == null || cleanName.length() < 2 || cleanName.length() > 120
                || !cleanEmail.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new IllegalArgumentException("Enter a valid name, email, and account role.");
        }
        if (password == null || password.length < 8 || password.length > 128) {
            throw new IllegalArgumentException("Password must be between 8 and 128 characters.");
        }
        long id = users.create(cleanName, cleanEmail, PasswordHasher.hash(password), role);
        return new UserAccount(id, cleanName, cleanEmail, role, true, null);
    }

    public void updateManagedAccount(long userId, String name, String email) throws SQLException {
        String cleanName = name == null ? "" : name.trim();
        String cleanEmail = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        if (userId <= 0 || cleanName.length() < 2 || cleanName.length() > 120
                || !cleanEmail.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new IllegalArgumentException("Enter a valid name and email address.");
        }
        users.updateManagedAccount(userId, cleanName, cleanEmail);
    }
}
