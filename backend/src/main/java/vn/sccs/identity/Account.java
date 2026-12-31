package vn.sccs.identity;

import jakarta.persistence.*;

@Entity
@Table(name = "accounts")
public class Account {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, length = 254)
    private String email;
    @Column(nullable = false)
    private String passwordHash;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    private Role role;
    @Column(nullable = false)
    private boolean enabled;
    @Column(name = "student_code", unique = true, length = 32)
    private String studentCode;
    @Column(name = "full_name", length = 120)
    private String fullName;
    @Column(length = 20)
    private String phone;
    @Column(name = "auto_payment_enabled", nullable = false)
    private boolean autoPaymentEnabled;

    protected Account() {}
    public Account(String email, String passwordHash, Role role, boolean enabled) {
        this(email, passwordHash, role, enabled, null, null, null);
    }
    public Account(String email, String passwordHash, Role role, boolean enabled,
                   String studentCode, String fullName, String phone) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.enabled = enabled;
        this.studentCode = studentCode;
        this.fullName = fullName;
        this.phone = phone;
    }
    public Long getId() { return id; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public Role getRole() { return role; }
    public boolean isEnabled() { return enabled; }
    public String getStudentCode() { return studentCode; }
    public String getFullName() { return fullName; }
    public String getPhone() { return phone; }
    public boolean isAutoPaymentEnabled() { return autoPaymentEnabled; }

    public void updateProfile(String studentCode, String fullName, String phone) {
        this.studentCode = studentCode;
        this.fullName = fullName;
        this.phone = phone;
    }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public void setRole(Role role) { this.role = role; }
    public void setAutoPaymentEnabled(boolean autoPaymentEnabled) { this.autoPaymentEnabled = autoPaymentEnabled; }
}
