package com.myserv.servdesk.dto;

public class AuthUserDto {
    private String name;
    private String email;
    private String role;
    private String roleTitle;
    private String avatar;
    private boolean isVendor;
    private String dept;

    public AuthUserDto() {}

    public AuthUserDto(String name, String email, String role, String roleTitle, String avatar, boolean isVendor, String dept) {
        this.name = name;
        this.email = email;
        this.role = role;
        this.roleTitle = roleTitle;
        this.avatar = avatar;
        this.isVendor = isVendor;
        this.dept = dept;
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }

    public String getRoleTitle() { return roleTitle; }
    public void setRoleTitle(String roleTitle) { this.roleTitle = roleTitle; }

    public String getAvatar() { return avatar; }
    public void setAvatar(String avatar) { this.avatar = avatar; }

    public boolean isVendor() { return isVendor; }
    public void setVendor(boolean vendor) { isVendor = vendor; }

    public String getDept() { return dept; }
    public void setDept(String dept) { this.dept = dept; }
}
