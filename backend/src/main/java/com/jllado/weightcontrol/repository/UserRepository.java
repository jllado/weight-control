package com.jllado.weightcontrol.repository;

import com.jllado.weightcontrol.domain.AccessRole;
import com.jllado.weightcontrol.domain.User;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);
    Optional<User> findByGoogleSub(String googleSub);

    List<User> findByAccessRoleAndAccessRevokedFalse(AccessRole role);
    List<User> findByAccessRoleOrderByEmail(AccessRole role);
    Optional<User> findByEmailAndAccessRoleAndAccessRevokedFalse(String email, AccessRole role);

    @Query("""
        select u.accessRole from User u
        where u.id = :id and u.email = :email and u.sessionVersion = :version
        and u.accessRole is not null and u.accessRevoked = false
        and (u.accessRole = com.jllado.weightcontrol.domain.AccessRole.OWNER or u.googleSub is not null)
        """)
    Optional<AccessRole> sessionRole(Long id, String email, long version);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.email = :email")
    Optional<User> findByEmailForUpdate(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select user from User user where user.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);
}
