package vn.sccs.identity.control;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import vn.sccs.identity.model.ChangePasswordRequest;
import vn.sccs.identity.model.RegisterStudentRequest;
import vn.sccs.identity.model.UpdateProfileRequest;
import vn.sccs.identity.service.StudentIdentityService;
import vn.sccs.identity.view.StudentProfileResponse;

@RestController
public class StudentController {
    private final StudentIdentityService identityService;

    public StudentController(StudentIdentityService identityService) {
        this.identityService = identityService;
    }

    @PostMapping("/api/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public StudentProfileResponse register(@Valid @RequestBody RegisterStudentRequest req) {
        return identityService.registerStudent(req);
    }

    @GetMapping("/api/students/me")
    public StudentProfileResponse getMyProfile(@AuthenticationPrincipal Jwt jwt) {
        return identityService.getProfile(Long.valueOf(jwt.getSubject()));
    }

    @PutMapping("/api/students/me")
    public StudentProfileResponse updateMyProfile(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpdateProfileRequest req) {
        return identityService.updateProfile(Long.valueOf(jwt.getSubject()), req);
    }

    @PutMapping("/api/students/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeMyPassword(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ChangePasswordRequest req) {
        identityService.changePassword(Long.valueOf(jwt.getSubject()), req);
    }

    @GetMapping("/api/admin/students")
    public List<StudentProfileResponse> listStudents() {
        return identityService.listStudents();
    }

    @PostMapping("/api/admin/students")
    @ResponseStatus(HttpStatus.CREATED)
    public StudentProfileResponse createStudent(@Valid @RequestBody RegisterStudentRequest req) {
        return identityService.registerStudent(req);
    }
}
