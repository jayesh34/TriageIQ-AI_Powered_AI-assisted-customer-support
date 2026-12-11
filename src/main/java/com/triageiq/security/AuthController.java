package com.triageiq.security;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import com.triageiq.common.TriageException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final boolean demoUsersEnabled;
    private final AuthWorkflowService authWorkflowService;

    public AuthController(UserRepository users, PasswordEncoder passwordEncoder,
                          JwtEncoder jwtEncoder,
                          @Value("${triageiq.auth.demo-users-enabled:false}")
                          boolean demoUsersEnabled,
                          AuthWorkflowService authWorkflowService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.demoUsersEnabled = demoUsersEnabled;
        this.authWorkflowService = authWorkflowService;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        User user = users.findActiveByTenantSlugAndEmail(
                        request.tenantSlug().trim().toLowerCase(Locale.ROOT), request.email())
                .orElseThrow(() -> new TriageException(
                        HttpStatus.UNAUTHORIZED, "Invalid credentials", "/problems/authentication"));
        if (!demoUsersEnabled && List.of(
                "client@acme.test", "agent@acme.test", "lead@acme.test",
                "admin@acme.test", "auditor@acme.test")
                .contains(user.email().toLowerCase(Locale.ROOT))) {
            throw new TriageException(
                    HttpStatus.UNAUTHORIZED, "Invalid credentials", "/problems/authentication");
        }
        if (!passwordEncoder.matches(request.password(), user.passwordHash())) {
            throw new TriageException(
                    HttpStatus.UNAUTHORIZED, "Invalid credentials", "/problems/authentication");
        }

        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("triageiq")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(3600))
                .subject(user.id().toString())
                .claim("user_id", user.id().toString())
                .claim("tenant_id", user.tenantId().toString())
                .claim("roles", List.of(user.role()))
                .claim("token_version", user.tokenVersion())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(
                JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new LoginResponse(token, "Bearer", 3600);
    }

    @GetMapping("/workspaces")
    public List<AuthWorkflowService.WorkspaceOption> searchWorkspaces(
            @RequestParam(required = false) String q) {
        if (q != null && q.length() > 100) {
            throw new TriageException(HttpStatus.BAD_REQUEST,
                    "Workspace search must be no more than 100 characters",
                    "/problems/invalid-workspace-search");
        }
        return authWorkflowService.searchWorkspaces(q);
    }

    @PostMapping("/signup/{workspaceSlug}")
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse signupCustomer(
            @PathVariable String workspaceSlug,
            @Valid @RequestBody CustomerSignupRequest request) {
        authWorkflowService.signupCustomer(
                workspaceSlug, request.email(), request.fullName(), request.password());
        return new MessageResponse(
                "If the workspace is available, a verification email will be sent.");
    }

    @PostMapping("/signup/company")
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse signupCompany(@Valid @RequestBody CompanySignupRequest request) {
        authWorkflowService.signupCompany(
                request.companyName(), request.workspaceSlug(), request.adminName(),
                request.adminEmail(), request.password());
        return new MessageResponse(
                "Check your email to verify the company address and create the workspace.");
    }

    @PostMapping("/verify-email")
    public AuthWorkflowService.VerificationResult verifyEmail(
            @Valid @RequestBody TokenRequest request) {
        return authWorkflowService.verifyEmail(request.token());
    }

    @PostMapping("/resend-verification")
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse resendVerification(@Valid @RequestBody AccountRequest request) {
        authWorkflowService.resendCustomerVerification(
                request.tenantSlug(), request.email());
        return new MessageResponse("If the account needs verification, an email will be sent.");
    }

    @PostMapping("/resend-company-verification")
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse resendCompanyVerification(
            @Valid @RequestBody AccountRequest request) {
        authWorkflowService.resendCompanyVerification(
                request.tenantSlug(), request.email());
        return new MessageResponse("If a company signup is pending, a verification email will be sent.");
    }

    @PostMapping("/forgot-password")
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse forgotPassword(@Valid @RequestBody AccountRequest request) {
        authWorkflowService.requestPasswordReset(request.tenantSlug(), request.email());
        return new MessageResponse("If the account exists, password reset instructions will be sent.");
    }

    @PostMapping("/reset-password")
    public MessageResponse resetPassword(@Valid @RequestBody PasswordActionRequest request) {
        authWorkflowService.resetPassword(request.token(), request.password());
        return new MessageResponse("Password updated. You can now sign in.");
    }

    @PostMapping("/accept-invitation")
    public MessageResponse acceptInvitation(@Valid @RequestBody PasswordActionRequest request) {
        authWorkflowService.acceptInvitation(request.token(), request.password());
        return new MessageResponse("Invitation accepted. You can now sign in.");
    }

    public record LoginRequest(
            @NotBlank @jakarta.validation.constraints.Size(max = 100) String tenantSlug,
            @Email @NotBlank String email,
            @NotBlank String password
    ) {}

    public record CustomerSignupRequest(
            @Email @NotBlank @Size(max = 255) String email,
            @NotBlank @Size(max = 255) String fullName,
            @NotBlank @Size(min = 12, max = 72) String password) {}

    public record CompanySignupRequest(
            @NotBlank @Size(max = 255) String companyName,
            @NotBlank @Size(max = 100) String workspaceSlug,
            @NotBlank @Size(max = 255) String adminName,
            @Email @NotBlank @Size(max = 255) String adminEmail,
            @NotBlank @Size(min = 12, max = 72) String password) {}

    public record AccountRequest(
            @NotBlank @Size(max = 100) String tenantSlug,
            @Email @NotBlank @Size(max = 255) String email) {}

    public record TokenRequest(@NotBlank @Size(max = 128) String token) {}
    public record PasswordActionRequest(
            @NotBlank @Size(max = 128) String token,
            @NotBlank @Size(min = 12, max = 72) String password) {}
    public record MessageResponse(String message) {}
    public record LoginResponse(String accessToken, String tokenType, long expiresInSeconds) {}
}
