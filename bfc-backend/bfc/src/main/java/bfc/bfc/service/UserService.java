package bfc.bfc.service;

import bfc.bfc.config.JwtService;
import bfc.bfc.dto.CreateUserRequest;
import bfc.bfc.dto.LoginRequest;
import bfc.bfc.dto.LoginResponse;
import bfc.bfc.dto.UpdateProfileRequest;
import bfc.bfc.dto.UpdateUserRequest;
import bfc.bfc.dto.UserResponse;
import bfc.bfc.entities.User;
import bfc.bfc.entities.UserRole;
import bfc.bfc.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
public class UserService {

    private static final int MIN_PASSWORD_LENGTH = 15;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final PasswordChangeService passwordChangeService;

    public UserService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       PasswordChangeService passwordChangeService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.passwordChangeService = passwordChangeService;
    }

    /**
     * Save the profile change and, when a new password is given, send the
     * confirmation code. One transaction: if the code cannot be emailed,
     * nothing is saved (name and email stay as they were).
     */
    @Transactional
    public LoginResponse updateCredentials(User user, UpdateProfileRequest request) {
        LoginResponse loginResponse = updateProfile(user, request);

        // A new password needs an email confirmation code before it is applied.
        String newPassword = request.getNewPassword();
        if (newPassword != null && !newPassword.trim().isEmpty()) {
            passwordChangeService.requestChange(user.getId(), newPassword);
        }
        return loginResponse;
    }

    public User authenticate(String email, String password) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("Invalid email or password"));
        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new IllegalArgumentException("Invalid email or password");
        }
        return user;
    }

    public LoginResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new RuntimeException("Invalid email or password"));

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new RuntimeException("Invalid email or password");
        }

        String token = jwtService.generateToken(user);

        return LoginResponse.builder()
                .token(token)
                .name(user.getName())
                .email(user.getEmail())
                .role(roleName(user))
                .build();
    }

    /** Issue a token for a user that was already verified (e.g. after TOTP setup). */
    public LoginResponse issueToken(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found"));
        return LoginResponse.builder()
                .token(jwtService.generateToken(user))
                .name(user.getName())
                .email(user.getEmail())
                .role(roleName(user))
                .build();
    }

    public LoginResponse updateProfile(User user, UpdateProfileRequest request) {
        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
            throw new IllegalArgumentException("Current password is incorrect");
        }

        String newEmail = request.getEmail().trim();
        if (!newEmail.equalsIgnoreCase(user.getEmail()) && userRepository.existsByEmail(newEmail)) {
            throw new IllegalArgumentException("Email is already in use");
        }

        // A new password is only checked here. It is stored and applied later,
        // after the user confirms the code sent by email (PasswordChangeService).
        String newPassword = request.getNewPassword();
        if (newPassword != null && !newPassword.trim().isEmpty()
                && newPassword.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("New password must be at least 15 characters");
        }

        user.setName(request.getName().trim());
        user.setEmail(newEmail);

        User saved = userRepository.save(user);
        // (called inside updateCredentials so a failed code email rolls this back)

        // Token carries the email as its subject: issue a fresh one so the
        // current session keeps working after an email change.
        return LoginResponse.builder()
                .token(jwtService.generateToken(saved))
                .name(saved.getName())
                .email(saved.getEmail())
                .role(roleName(saved))
                .build();
    }

    public List<UserResponse> listUsers() {
        return userRepository.findAll().stream()
                .sorted(Comparator.comparing(User::getId))
                .map(this::toResponse)
                .toList();
    }

    public UserResponse createUser(CreateUserRequest request) {
        String email = request.getEmail().trim();
        if (userRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("Email is already in use");
        }

        String password = request.getPassword();
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("Password must be at least 15 characters");
        }

        UserRole role = request.getRole() != null ? request.getRole() : UserRole.USER;
        User user = User.builder()
                .name(request.getName().trim())
                .email(email)
                .password(passwordEncoder.encode(password))
                .role(role)
                .build();

        return toResponse(userRepository.save(user));
    }

    public UserResponse updateUser(Long id, UpdateUserRequest request, User actingUser) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        String email = request.getEmail().trim();
        if (!email.equalsIgnoreCase(user.getEmail()) && userRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("Email is already in use");
        }

        UserRole currentRole = user.getRole() != null ? user.getRole() : UserRole.USER;
        UserRole newRole = request.getRole() != null ? request.getRole() : currentRole;
        if (newRole != currentRole) {
            if (actingUser != null && id.equals(actingUser.getId())) {
                throw new IllegalArgumentException("You cannot change your own role");
            }
            if (currentRole == UserRole.ADMIN && newRole != UserRole.ADMIN
                    && userRepository.countByRole(UserRole.ADMIN) <= 1) {
                throw new IllegalArgumentException("At least one admin account is required");
            }
        }

        String newPassword = request.getPassword();
        if (newPassword != null && !newPassword.trim().isEmpty()) {
            if (newPassword.length() < MIN_PASSWORD_LENGTH) {
                throw new IllegalArgumentException("Password must be at least 15 characters");
            }
            user.setPassword(passwordEncoder.encode(newPassword));
        }

        user.setName(request.getName().trim());
        user.setEmail(email);
        user.setRole(newRole);

        return toResponse(userRepository.save(user));
    }

    public void deleteUser(Long id, User actingUser) {
        if (actingUser != null && id.equals(actingUser.getId())) {
            throw new IllegalArgumentException("You cannot delete your own account");
        }

        User user = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        UserRole role = user.getRole() != null ? user.getRole() : UserRole.USER;
        if (role == UserRole.ADMIN && userRepository.countByRole(UserRole.ADMIN) <= 1) {
            throw new IllegalArgumentException("At least one admin account is required");
        }

        userRepository.delete(user);
    }

    private static String roleName(User user) {
        return (user.getRole() != null ? user.getRole() : UserRole.USER).name();
    }

    private UserResponse toResponse(User user) {
        return UserResponse.builder()
                .id(user.getId())
                .name(user.getName())
                .email(user.getEmail())
                .role(roleName(user))
                .build();
    }
}
