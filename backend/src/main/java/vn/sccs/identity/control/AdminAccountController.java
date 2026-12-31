package vn.sccs.identity.control;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import vn.sccs.identity.model.UpdateAccountRoleRequest;
import vn.sccs.identity.model.UpdateAccountStatusRequest;
import vn.sccs.identity.service.StudentIdentityService;
import vn.sccs.identity.view.StudentProfileResponse;

@RestController
@RequestMapping("/api/admin/accounts")
@PreAuthorize("hasRole('ADMIN')")
public class AdminAccountController {
    private final StudentIdentityService identityService;

    public AdminAccountController(StudentIdentityService identityService) {
        this.identityService = identityService;
    }

    @GetMapping
    public List<StudentProfileResponse> listAccounts() {
        return identityService.listAllAccounts();
    }

    @PatchMapping("/{id}/role")
    public StudentProfileResponse updateRole(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody UpdateAccountRoleRequest request) {
        return identityService.updateAccountRole(Long.valueOf(jwt.getSubject()), id, request.role());
    }

    @PatchMapping("/{id}/status")
    public StudentProfileResponse updateStatus(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody UpdateAccountStatusRequest request) {
        return identityService.updateAccountStatus(Long.valueOf(jwt.getSubject()), id, request.enabled());
    }
}
