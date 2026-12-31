package vn.sccs.identity.service;

import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import vn.sccs.audit.service.AuditService;
import vn.sccs.identity.Account;
import vn.sccs.identity.AccountRepository;
import vn.sccs.identity.Role;
import vn.sccs.identity.model.ChangePasswordRequest;
import vn.sccs.identity.model.RegisterStudentRequest;
import vn.sccs.identity.model.UpdateAutoPaymentRequest;
import vn.sccs.identity.model.UpdateProfileRequest;
import vn.sccs.identity.view.AutoPaymentResponse;
import vn.sccs.identity.view.StudentProfileResponse;
import vn.sccs.otp.entity.OtpPurpose;
import vn.sccs.otp.service.OtpService;

@Service
public class StudentIdentityService {
    private final AccountRepository accounts;
    private final PasswordEncoder passwords;
    private final OtpService otpService;
    private final AuditService auditService;

    public StudentIdentityService(
            AccountRepository accounts,
            PasswordEncoder passwords,
            OtpService otpService,
            AuditService auditService) {
        this.accounts = accounts;
        this.passwords = passwords;
        this.otpService = otpService;
        this.auditService = auditService;
    }

    @Transactional
    public StudentProfileResponse registerStudent(RegisterStudentRequest req) {
        String email = normalizeEmail(req.email());
        String studentCode = req.studentCode().trim();
        if (accounts.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
        }
        if (accounts.existsByStudentCode(studentCode)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Student code already registered");
        }
        Account account = new Account(
            email,
            passwords.encode(req.password()),
            Role.STUDENT,
            true,
            studentCode,
            req.fullName().trim(),
            req.phone().trim()
        );
        return StudentProfileResponse.from(accounts.save(account));
    }

    @Transactional
    public StudentProfileResponse adminCreateStudent(Long actorAccountId, RegisterStudentRequest req) {
        StudentProfileResponse created = registerStudent(req);
        auditService.record(
            actorAccountId,
            "ADMIN_CREATE_STUDENT",
            "ACCOUNT",
            String.valueOf(created.id()),
            "SUCCESS",
            "Created student account email=" + created.email()
        );
        return created;
    }

    @Transactional(readOnly = true)
    public StudentProfileResponse getProfile(Long accountId) {
        return StudentProfileResponse.from(findAccount(accountId));
    }

    @Transactional
    public StudentProfileResponse updateProfile(Long accountId, UpdateProfileRequest req) {
        Account account = findAccount(accountId);
        String studentCode = req.studentCode().trim();
        if (accounts.existsByStudentCodeAndIdNot(studentCode, accountId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Student code already in use");
        }
        account.updateProfile(studentCode, req.fullName().trim(), req.phone().trim());
        return StudentProfileResponse.from(accounts.save(account));
    }

    @Transactional
    public void changePassword(Long accountId, ChangePasswordRequest req) {
        Account account = findAccount(accountId);
        if (!passwords.matches(req.currentPassword(), account.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Current password is incorrect");
        }
        account.setPasswordHash(passwords.encode(req.newPassword()));
        accounts.save(account);
    }

    @Transactional(readOnly = true)
    public AutoPaymentResponse getAutoPayment(Long accountId) {
        Account account = findAccount(accountId);
        return new AutoPaymentResponse(account.getId(), account.isAutoPaymentEnabled());
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public AutoPaymentResponse updateAutoPayment(Long accountId, UpdateAutoPaymentRequest req) {
        Account account = findAccount(accountId);
        otpService.verifyOtp(accountId, req.challengeId(), req.otpCode(), OtpPurpose.AUTO_PAYMENT_TOGGLE);
        account.setAutoPaymentEnabled(req.enabled());
        accounts.save(account);
        auditService.record(
            accountId,
            "AUTO_PAYMENT_TOGGLED",
            "ACCOUNT",
            String.valueOf(account.getId()),
            "SUCCESS",
            "autoPaymentEnabled=" + req.enabled()
        );
        return new AutoPaymentResponse(account.getId(), account.isAutoPaymentEnabled());
    }

    @Transactional(readOnly = true)
    public List<StudentProfileResponse> listStudents() {
        return accounts.findByRole(Role.STUDENT).stream()
            .map(StudentProfileResponse::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public List<StudentProfileResponse> listAllAccounts() {
        return accounts.findAll().stream()
            .map(StudentProfileResponse::from)
            .toList();
    }

    @Transactional
    public StudentProfileResponse updateAccountRole(Long actorAccountId, Long targetAccountId, Role newRole) {
        Account target = findAccount(targetAccountId);
        if (actorAccountId.equals(targetAccountId) && newRole != Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Admin cannot remove own ADMIN role");
        }
        Role previousRole = target.getRole();
        target.setRole(newRole);
        Account saved = accounts.save(target);
        auditService.record(
            actorAccountId,
            "ADMIN_UPDATE_ROLE",
            "ACCOUNT",
            String.valueOf(saved.getId()),
            "SUCCESS",
            "role changed from " + previousRole + " to " + newRole
        );
        return StudentProfileResponse.from(saved);
    }

    @Transactional
    public StudentProfileResponse updateAccountStatus(Long actorAccountId, Long targetAccountId, boolean enabled) {
        Account target = findAccount(targetAccountId);
        if (actorAccountId.equals(targetAccountId) && !enabled) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Admin cannot disable own account");
        }
        target.setEnabled(enabled);
        Account saved = accounts.save(target);
        auditService.record(
            actorAccountId,
            "ADMIN_UPDATE_ACCOUNT_STATUS",
            "ACCOUNT",
            String.valueOf(saved.getId()),
            "SUCCESS",
            "enabled=" + enabled
        );
        return StudentProfileResponse.from(saved);
    }

    private Account findAccount(Long accountId) {
        return accounts.findById(accountId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found"));
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
