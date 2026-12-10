package com.aldemar.aquasample.backend;

import jakarta.persistence.*;

/** Cuenta de la app: el Administrador asigna su rol y puede desactivarla. */
@Entity
@Table(name = "user_account", uniqueConstraints = @UniqueConstraint(name = "uq_user_email", columnNames = "email"))
public class UserAccount {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 120) private String email;
    @Column(length = 100) private String displayName;
    @Column(nullable = false, length = 20) private String role = "OPERATOR";
    @Column(nullable = false) private boolean active = true;

    protected UserAccount() {}

    public UserAccount(String email, String displayName, String role, boolean active) {
        this.email = email.trim().toLowerCase();
        this.displayName = displayName;
        this.role = role;
        this.active = active;
    }

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String v) { displayName = v; }
    public String getRole() { return role; }
    public void setRole(String v) { role = v; }
    public boolean isActive() { return active; }
    public void setActive(boolean v) { active = v; }
}
