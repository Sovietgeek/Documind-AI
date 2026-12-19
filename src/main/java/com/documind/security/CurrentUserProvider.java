package com.documind.security;

import com.documind.entity.User;

/**
 * Resolves the owner of the current request.
 *
 * <p>Phase 2 uses a single local demo user. Phase 7 replaces this with the
 * authenticated user from Spring Security without changing document services.</p>
 */
public interface CurrentUserProvider {

	User currentUser();
}
