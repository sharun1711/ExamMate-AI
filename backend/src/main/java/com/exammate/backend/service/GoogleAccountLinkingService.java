package com.exammate.backend.service;

import com.exammate.backend.entity.User;
import com.exammate.backend.exception.ApiException;
import com.exammate.backend.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;

@Service
public class GoogleAccountLinkingService {

    private final UserRepository userRepository;

    public GoogleAccountLinkingService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional
    public User resolveOrLinkUser(
            String googleSub,
            String email,
            boolean emailVerified,
            String name,
            String avatarUrl) {

        if (googleSub == null || googleSub.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Google account identifier is missing.");
        }
        if (email == null || email.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Google account email is missing.");
        }
        if (!emailVerified) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "Your Google email address is not verified. Please verify it with Google before signing in."
            );
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        String resolvedName = (name == null || name.isBlank())
                ? normalizedEmail.substring(0, normalizedEmail.indexOf('@'))
                : name.trim();

        Optional<User> byGoogleId = userRepository.findByGoogleId(googleSub.trim());
        if (byGoogleId.isPresent()) {
            User existing = byGoogleId.get();
            if ((existing.getAvatarUrl() == null || existing.getAvatarUrl().isBlank())
                    && avatarUrl != null && !avatarUrl.isBlank()) {
                existing.setAvatarUrl(avatarUrl);
            }
            existing.setEmailVerified(true);
            return userRepository.save(existing);
        }

        Optional<User> byEmail = userRepository.findByEmailIgnoreCase(normalizedEmail);
        if (byEmail.isPresent()) {
            User existing = byEmail.get();
            if (existing.getGoogleId() != null
                    && !existing.getGoogleId().isBlank()
                    && !existing.getGoogleId().equals(googleSub.trim())) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "This email is already linked to a different Google account."
                );
            }

            existing.setGoogleId(googleSub.trim());
            existing.setEmailVerified(true);
            if (avatarUrl != null && !avatarUrl.isBlank()) {
                existing.setAvatarUrl(avatarUrl);
            }
            if (existing.getPassword() != null && !existing.getPassword().isBlank()) {
                existing.setAuthProvider("LOCAL,GOOGLE");
            } else {
                existing.setAuthProvider("GOOGLE");
            }
            return userRepository.save(existing);
        }

        User newUser = new User();
        newUser.setName(resolvedName);
        newUser.setEmail(normalizedEmail);
        newUser.setPassword(null);
        newUser.setRole("STUDENT");
        newUser.setAuthProvider("GOOGLE");
        newUser.setGoogleId(googleSub.trim());
        newUser.setEmailVerified(true);
        if (avatarUrl != null && !avatarUrl.isBlank()) {
            newUser.setAvatarUrl(avatarUrl);
        }
        return userRepository.save(newUser);
    }
}
