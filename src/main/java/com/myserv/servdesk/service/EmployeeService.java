package com.myserv.servdesk.service;

import com.myserv.servdesk.dto.EmployeeDtos.*;
import com.myserv.servdesk.exception.ApiException;
import com.myserv.servdesk.model.Employee;
import com.myserv.servdesk.model.Role;
import com.myserv.servdesk.repository.EmployeeRepository;
import com.myserv.servdesk.security.ServDeskPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${servdesk.corporate-domain:myserv.com}")
    private String corporateDomain;

    public EmployeeService(EmployeeRepository employeeRepository, PasswordEncoder passwordEncoder) {
        this.employeeRepository = employeeRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public List<EmployeeDto> listEmployees() {
        return employeeRepository.findAll().stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public CreateEmployeeResponse provisionEmployee(CreateEmployeeRequest req) {
        String name = req.getName() != null ? req.getName().trim() : "";
        String email = req.getEmail() != null ? req.getEmail().trim().toLowerCase() : "";
        String dept = req.getDept() != null ? req.getDept().trim() : "Engineering";

        if (name.isEmpty() || email.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Name and corporate email are required.");
        }

        if (!isCorporateEmail(email)) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Email must belong to the corporate domain @" + corporateDomain + ".");
        }

        if (employeeRepository.existsByEmailIgnoreCase(email)) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "An employee with this email is already provisioned in the directory.");
        }

        Role role;
        try {
            role = Role.valueOf(req.getRole() != null ? req.getRole().trim().toUpperCase() : "EMPLOYEE");
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid RBAC role.");
        }

        String initialPassword = computeDefaultPassword(email);
        String initials = computeInitials(name, "U");

        Employee employee = new Employee(
                name,
                email,
                passwordEncoder.encode(initialPassword),
                role,
                dept,
                initials,
                false
        );

        Employee saved = employeeRepository.save(employee);
        return new CreateEmployeeResponse(toDto(saved), initialPassword);
    }

    @Transactional
    public void deleteEmployee(String email, ServDeskPrincipal principal) {
        if (email == null || email.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Email is required.");
        }
        if (principal != null && email.equalsIgnoreCase(principal.getEmail())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot delete your own active administrative account.");
        }
        Employee emp = employeeRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Employee not found."));
        employeeRepository.delete(emp);
    }

    public boolean isCorporateEmail(String email) {
        if (email == null || !email.contains("@")) return false;
        String[] parts = email.split("@", 2);
        return parts.length == 2 && parts[1].equalsIgnoreCase(corporateDomain);
    }

    public String computeDefaultPassword(String email) {
        if (email == null || !email.contains("@")) return "12345";
        String local = email.split("@")[0];
        return local.substring(0, Math.min(5, local.length())).toLowerCase();
    }

    public String computeInitials(String name, String fallback) {
        if (name == null || name.isBlank()) return fallback;
        String initials = Arrays.stream(name.trim().split("\\s+"))
                .filter(s -> !s.isEmpty())
                .map(s -> s.substring(0, 1).toUpperCase())
                .limit(2)
                .collect(Collectors.joining());
        return initials.isEmpty() ? fallback : initials;
    }

    public EmployeeDto toDto(Employee emp) {
        return new EmployeeDto(
                emp.getId(),
                emp.getName(),
                emp.getEmail(),
                emp.getRole().name(),
                emp.getDept(),
                emp.getAvatar(),
                emp.isPasswordChanged()
        );
    }
}
