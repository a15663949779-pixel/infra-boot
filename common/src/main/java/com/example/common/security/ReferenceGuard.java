package com.example.common.security;
/** Domain reference checks run in the caller's transaction. */
public interface ReferenceGuard {
    default void lock() {}
    default void user(Long id) {}
    default void role(Long id) {}
    default void dictionary(String type, String value) {}
}
