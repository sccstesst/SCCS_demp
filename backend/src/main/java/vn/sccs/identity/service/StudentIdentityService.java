package vn.sccs.identity.service;

import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import vn.sccs.identity.Account;
import vn.sccs.identity.AccountRepository;
import vn.sccs.identity.Role;
import vn.sccs.identity.model.ChangePasswordRequest;
import vn.sccs.identity.model.RegisterStudentRequest;
import vn.sccs.identity.model.UpdateProfileRequest;
import vn.sccs.identity.view.StudentProfileResponse;

@Service
public class StudentIdentityService {
    private final AccountRepository accounts;
    private final PasswordEncoder passwords;

    public StudentIdentityService(AccountRepository accounts, PasswordEncoder passwords) {
        this.accounts = accounts;
        this.passwords = passwords;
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
    public List<StudentProfileResponse> listStudents() {
        return accounts.findByRole(Role.STUDENT).stream()
            .map(StudentProfileResponse::from)
            .toList();
    }

    private Account findAccount(Long accountId) {
        return accounts.findById(accountId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found"));
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
