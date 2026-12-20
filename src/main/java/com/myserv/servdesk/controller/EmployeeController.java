package com.myserv.servdesk.controller;

import com.myserv.servdesk.dto.EmployeeDtos.*;
import com.myserv.servdesk.security.ServDeskPrincipal;
import com.myserv.servdesk.service.EmployeeService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/employees")
public class EmployeeController {

    private final EmployeeService employeeService;

    public EmployeeController(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'SERVICE_PROVIDER')")
    public ResponseEntity<List<EmployeeDto>> listAll() {
        return ResponseEntity.ok(employeeService.listEmployees());
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'SERVICE_PROVIDER')")
    public ResponseEntity<CreateEmployeeResponse> provision(@RequestBody CreateEmployeeRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(employeeService.provisionEmployee(req));
    }

    @DeleteMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'SERVICE_PROVIDER')")
    public ResponseEntity<Map<String, String>> delete(@RequestParam String email,
                                                      @AuthenticationPrincipal ServDeskPrincipal principal) {
        employeeService.deleteEmployee(email, principal);
        return ResponseEntity.ok(Map.of("message", "Employee removed"));
    }
}
