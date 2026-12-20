package com.myserv.servdesk.security;

import java.io.Serializable;

public class ServDeskPrincipal implements Serializable {

    private final String email;
    private String name;
    private final String role;
    private final String roleTitle;
    private String avatar;
    private final boolean vendor;
    private final String dept;

    public ServDeskPrincipal(String email, String name, String role, String roleTitle, String avatar, boolean vendor, String dept) {
        this.email = email;
        this.name = name;
        this.role = role;
        this.roleTitle = roleTitle;
        this.avatar = avatar;
        this.vendor = vendor;
        this.dept = dept;
    }

    public String getEmail() { return email; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getRole() { return role; }
    public String getRoleTitle() { return roleTitle; }
    public String getAvatar() { return avatar; }
    public void setAvatar(String avatar) { this.avatar = avatar; }
    public boolean isVendor() { return vendor; }
    public String getDept() { return dept; }
}
