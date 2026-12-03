package ma.youcode.affiliatlink.auth.entity;

import ma.youcode.affiliatlink.auth.enums.Role;

import jakarta.persistence.*;

@Entity
@Table(name = "auth_accounts")
public class AuthAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "login_email", nullable = false, unique = true)
    private String loginEmail;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @Column(name = "profile_id", unique = true)
    private Long profileId;

    @Column(nullable = false)
    private boolean enabled = true;

    protected AuthAccount() {
    }

    public AuthAccount(String loginEmail, String passwordHash, Role role, Long profileId) {
        this.loginEmail = loginEmail;
        this.passwordHash = passwordHash;
        this.role = role;
        this.profileId = profileId;
    }
    public Long getId() {
        return id;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public Long getProfileId() {
        return profileId;
    }

    public boolean isEnabled() {
        return enabled;
    }
}