package com.myserv.servdesk.controller;

import com.myserv.servdesk.dto.AuthRequests.*;
import com.myserv.servdesk.dto.AuthUserDto;
import com.myserv.servdesk.exception.ApiException;
import com.myserv.servdesk.model.Employee;
import com.myserv.servdesk.repository.EmployeeRepository;
import com.myserv.servdesk.security.ServDeskPrincipal;
import com.myserv.servdesk.service.EmployeeService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final Map<String, String> ROLE_TITLES = Map.of(
            "EMPLOYEE", "Corporate Employee",
            "SERVICE_PROVIDER", "IT Support Tier",
            "ADMIN", "System Administrator"
    );

    private final EmployeeRepository employeeRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmployeeService employeeService;
    private final SecurityContextRepository securityContextRepository;

    @Value("${servdesk.corporate-domain:myserv.com}")
    private String corporateDomain;

    public AuthController(EmployeeRepository employeeRepository,
                          PasswordEncoder passwordEncoder,
                          EmployeeService employeeService,
                          SecurityContextRepository securityContextRepository) {
        this.employeeRepository = employeeRepository;
        this.passwordEncoder = passwordEncoder;
        this.employeeService = employeeService;
        this.securityContextRepository = securityContextRepository;
    }

    @PostMapping("/login")
    public ResponseEntity<AuthUserDto> login(@RequestBody LoginRequest req,
                                             HttpServletRequest request,
                                             HttpServletResponse response) {
        String email = req.getEmail() != null ? req.getEmail().trim().toLowerCase() : "";
        String password = req.getPassword() != null ? req.getPassword() : "";

        if (email.isEmpty() || password.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Please provide both corporate email and confidential password.");
        }

        if (!employeeService.isCorporateEmail(email)) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "Access Denied: Only corporate accounts ending with @" + corporateDomain + " are authorized.");
        }

        Employee account = employeeRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED,
                        "Account not found: Self-registration is disabled. Please contact the System Administrator to provision your ID."));

        if (!passwordEncoder.matches(password, account.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED,
                    "Authentication Failed: Incorrect password for " + email
                            + ". Note: Default password is the first 5 letters of your email.");
        }

        ServDeskPrincipal principal = new ServDeskPrincipal(
                account.getEmail(),
                account.getName(),
                account.getRole().name(),
                ROLE_TITLES.getOrDefault(account.getRole().name(), "Corporate User"),
                account.getAvatar(),
                false,
                account.getDept()
        );

        persistSecuritySession(principal, request, response);
        return ResponseEntity.ok(toDto(principal));
    }

    @PostMapping("/vendor-login")
    public ResponseEntity<AuthUserDto> vendorLogin(@RequestBody VendorLoginRequest req,
                                                   HttpServletRequest request,
                                                   HttpServletResponse response) {
        String email = req.getEmail() != null ? req.getEmail().trim().toLowerCase() : "";
        String password = req.getPassword() != null ? req.getPassword() : "";
        String totp = req.getTotpCode() != null ? req.getTotpCode().trim() : "";

        if (email.isEmpty() || password.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Vendor email and password are required.");
        }
        if (!totp.matches("\\d{6}")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "A valid 6-digit MFA TOTP code is required.");
        }

        String localPart = email.contains("@") ? email.split("@")[0] : email;
        String formattedName = Arrays.stream(localPart.replaceAll("[._]", " ").split("\\s+"))
                .filter(s -> !s.isEmpty())
                .map(s -> s.substring(0, 1).toUpperCase() + s.substring(1).toLowerCase())
                .collect(Collectors.joining(" ")) + " (Vendor)";

        ServDeskPrincipal principal = new ServDeskPrincipal(
                email,
                formattedName,
                "SERVICE_PROVIDER",
                "Third-Party Vendor (Tier 2)",
                employeeService.computeInitials(formattedName, "VN"),
                true,
                "External Partner"
        );

        persistSecuritySession(principal, request, response);
        return ResponseEntity.ok(toDto(principal));
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(Authentication auth) {
        if (auth == null || !(auth.getPrincipal() instanceof ServDeskPrincipal principal)) {
            return ResponseEntity.ok(Map.of("authenticated", false));
        }
        return ResponseEntity.ok(Map.of("authenticated", true, "user", toDto(principal)));
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
        return ResponseEntity.ok(Map.of("message", "Signed out of corporate session"));
    }

    @PutMapping("/profile")
    public ResponseEntity<AuthUserDto> updateProfile(@RequestBody ProfileUpdateRequest req,
                                                     Authentication auth,
                                                     HttpServletRequest request,
                                                     HttpServletResponse response) {
        if (auth == null || !(auth.getPrincipal() instanceof ServDeskPrincipal principal)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }

        if (principal.isVendor()) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "External vendor accounts are managed via external IdP.");
        }

        Employee currentEmp = employeeRepository.findByEmailIgnoreCase(principal.getEmail())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Account not found in corporate directory."));

        boolean isAdmin = "ADMIN".equals(principal.getRole());
        String currPwd = req.getCurrentPassword() != null ? req.getCurrentPassword().trim() : "";
        String newPwd = req.getNewPassword() != null ? req.getNewPassword().trim() : "";
        String newName = req.getName() != null ? req.getName().trim() : "";

        if (!isAdmin) {
            if (currPwd.isEmpty() || newPwd.isEmpty()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Current password and new password are required.");
            }
            if (newPwd.length() < 4) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "New password must be at least 4 characters long.");
            }
            if (!passwordEncoder.matches(currPwd, currentEmp.getPasswordHash())) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Current password verification failed. Please enter your valid current password.");
            }
            currentEmp.setPasswordHash(passwordEncoder.encode(newPwd));
            currentEmp.setPasswordChanged(true);
            employeeRepository.save(currentEmp);
            return ResponseEntity.ok(toDto(principal));
        }

        if (newName.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Admin Display Name cannot be empty.");
        }

        if (!newPwd.isEmpty() || !currPwd.isEmpty()) {
            if (currPwd.isEmpty() || newPwd.isEmpty()) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Please enter both current and new password to authorize a password change.");
            }
            if (newPwd.length() < 4) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "New password must be at least 4 characters long.");
            }
            if (!passwordEncoder.matches(currPwd, currentEmp.getPasswordHash())) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Current password verification failed. Please enter your valid current password.");
            }
            currentEmp.setPasswordHash(passwordEncoder.encode(newPwd));
            currentEmp.setPasswordChanged(true);
        }

        String initials = employeeService.computeInitials(newName, "AD");
        currentEmp.setName(newName);
        currentEmp.setAvatar(initials);
        employeeRepository.save(currentEmp);

        principal.setName(newName);
        principal.setAvatar(initials);
        persistSecuritySession(principal, request, response);

        return ResponseEntity.ok(toDto(principal));
    }

    private void persistSecuritySession(ServDeskPrincipal principal,
                                        HttpServletRequest request,
                                        HttpServletResponse response) {
        UsernamePasswordAuthenticationToken token = new UsernamePasswordAuthenticationToken(
                principal,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_" + principal.getRole()))
        );
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(token);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
    }

    private AuthUserDto toDto(ServDeskPrincipal p) {
        return new AuthUserDto(p.getName(), p.getEmail(), p.getRole(), p.getRoleTitle(),
                p.getAvatar(), p.isVendor(), p.getDept());
    }
}
