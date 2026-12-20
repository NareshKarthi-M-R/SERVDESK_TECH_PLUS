package com.myserv.servdesk.dto;

public class EmployeeDtos {

    public static class EmployeeDto {
        private Long id;
        private String name;
        private String email;
        private String role;
        private String dept;
        private String avatar;
        private boolean passwordChanged;

        public EmployeeDto() {}

        public EmployeeDto(Long id, String name, String email, String role, String dept, String avatar, boolean passwordChanged) {
            this.id = id;
            this.name = name;
            this.email = email;
            this.role = role;
            this.dept = dept;
            this.avatar = avatar;
            this.passwordChanged = passwordChanged;
        }

        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }
        public String getRole() { return role; }
        public void setRole(String role) { this.role = role; }
        public String getDept() { return dept; }
        public void setDept(String dept) { this.dept = dept; }
        public String getAvatar() { return avatar; }
        public void setAvatar(String avatar) { this.avatar = avatar; }
        public boolean isPasswordChanged() { return passwordChanged; }
        public void setPasswordChanged(boolean passwordChanged) { this.passwordChanged = passwordChanged; }
    }

    public static class CreateEmployeeRequest {
        private String name;
        private String email;
        private String role;
        private String dept;

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }
        public String getRole() { return role; }
        public void setRole(String role) { this.role = role; }
        public String getDept() { return dept; }
        public void setDept(String dept) { this.dept = dept; }
    }

    public static class CreateEmployeeResponse {
        private EmployeeDto employee;
        private String initialPassword;

        public CreateEmployeeResponse(EmployeeDto employee, String initialPassword) {
            this.employee = employee;
            this.initialPassword = initialPassword;
        }

        public EmployeeDto getEmployee() { return employee; }
        public void setEmployee(EmployeeDto employee) { this.employee = employee; }
        public String getInitialPassword() { return initialPassword; }
        public void setInitialPassword(String initialPassword) { this.initialPassword = initialPassword; }
    }
}
