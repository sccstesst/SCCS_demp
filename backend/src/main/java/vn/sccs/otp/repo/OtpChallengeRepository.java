package vn.sccs.otp.repo;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.sccs.otp.entity.OtpChallenge;
import vn.sccs.otp.entity.OtpPurpose;

public interface OtpChallengeRepository extends JpaRepository<OtpChallenge, String> {
    List<OtpChallenge> findByAccountIdAndPurposeAndUsedAtIsNullAndInvalidatedAtIsNull(
        Long accountId,
        OtpPurpose purpose
    );
}
