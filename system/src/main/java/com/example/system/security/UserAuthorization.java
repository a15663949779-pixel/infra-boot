package com.example.system.security;

import java.util.List;
import java.util.Set;

/** Authorities resolved from a single snapshot of the user's direct and domain roles. */
public record UserAuthorization(List<String> roles, Set<String> permissions) {
}
