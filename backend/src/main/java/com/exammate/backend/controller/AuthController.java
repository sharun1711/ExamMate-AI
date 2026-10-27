package com.exammate.backend.controller;

import com.exammate.backend.dto.RegisterRequest;
import com.exammate.backend.entity.User;
import com.exammate.backend.repository.UserRepository;

import com.exammate.backend.dto.LoginRequest;
import com.exammate.backend.dto.LoginResponse;
import com.exammate.backend.service.JwtService;

import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@CrossOrigin(origins = "http://localhost:5173")
public class AuthController {

   private final UserRepository userRepository;
private final PasswordEncoder passwordEncoder;
private final JwtService jwtService;

   public AuthController(
        UserRepository userRepository,
        PasswordEncoder passwordEncoder,
        JwtService jwtService) {

    this.userRepository = userRepository;
    this.passwordEncoder = passwordEncoder;
    this.jwtService = jwtService;
}

    @PostMapping("/register")
    public ResponseEntity<String> register(
            @RequestBody RegisterRequest request) {

        if (request.getName() == null ||
                request.getName().isBlank()) {

            return ResponseEntity
                    .badRequest()
                    .body("Name is required.");
        }

        if (request.getEmail() == null ||
                request.getEmail().isBlank()) {

            return ResponseEntity
                    .badRequest()
                    .body("Email is required.");
        }

        if (request.getPassword() == null ||
                request.getPassword().isBlank()) {

            return ResponseEntity
                    .badRequest()
                    .body("Password is required.");
        }

        if (userRepository.existsByEmail(request.getEmail())) {

            return ResponseEntity
                    .status(HttpStatus.CONFLICT)
                    .body("Email is already registered.");
        }

        String hashedPassword =
                passwordEncoder.encode(request.getPassword());

        User user = new User(
                request.getName(),
                request.getEmail(),
                hashedPassword
        );

        userRepository.save(user);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body("Registration successful.");
    }
    @PostMapping("/login")
public ResponseEntity<?> login(
        @RequestBody LoginRequest request) {

    if (request.getEmail() == null ||
            request.getEmail().isBlank()) {

        return ResponseEntity
                .badRequest()
                .body("Email is required.");
    }

    if (request.getPassword() == null ||
            request.getPassword().isBlank()) {

        return ResponseEntity
                .badRequest()
                .body("Password is required.");
    }

    Optional<User> userOptional =
            userRepository.findByEmail(request.getEmail());

    if (userOptional.isEmpty()) {

        return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body("Invalid email or password.");
    }

    User user = userOptional.get();

    boolean passwordMatches =
            passwordEncoder.matches(
                    request.getPassword(),
                    user.getPassword()
            );

    if (!passwordMatches) {

        return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body("Invalid email or password.");
    }

    String token =
            jwtService.generateToken(
                    user.getId(),
                    user.getEmail()
            );

    LoginResponse response =
            new LoginResponse(
                    user.getId(),
                    user.getName(),
                    user.getEmail(),
                    token
            );

    return ResponseEntity.ok(response);
}
}