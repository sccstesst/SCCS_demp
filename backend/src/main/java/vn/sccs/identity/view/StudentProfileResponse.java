package vn.sccs.identity.view;

import vn.sccs.identity.Account;

public record StudentProfileResponse(
    Long id,
    String studentCode,
    String fullName,
    String email,
    String phone,
    String role,
    boolean enabled,
    boolean autoPaymentEnabled
) {
    public static StudentProfileResponse from(Account account) {
        return new StudentProfileResponse(
            account.getId(),
            account.getStudentCode(),
            account.getFullName(),
            account.getEmail(),
            account.getPhone(),
            account.getRole().name(),
            account.isEnabled(),
            account.isAutoPaymentEnabled()
        );
    }
}
