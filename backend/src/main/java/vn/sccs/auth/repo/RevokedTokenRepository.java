package vn.sccs.auth.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.sccs.auth.entity.RevokedToken;

public interface RevokedTokenRepository extends JpaRepository<RevokedToken, String> {}
