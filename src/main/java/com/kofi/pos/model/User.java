package com.kofi.pos.model; // Domain-model package.

/** Local login account; the password is stored as salt and hash, never as text. */
public record User(
        String username,      // Login name (compared case-insensitively).
        String salt,          // Random Base64 salt mixed into the password hash.
        String passwordHash,  // PBKDF2 hash as hex; the real password is never stored.
        Role role) {          // What the account is allowed to do.

    /** Returns a copy with a new salt and password hash. */
    public User withPassword(String newSalt, String newHash) {
        return new User(username, newSalt, newHash, role);
    }
}
