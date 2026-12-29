package com.dawn.identity.repository;

import com.dawn.common.core.constant.URole;
import com.dawn.identity.model.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    @EntityGraph(attributePaths = "roles")
    Page<User> findAll(Pageable pageable);

    @EntityGraph(attributePaths = "roles")
    List<User> findByIdIn(List<Long> ids);

    @Override
    @EntityGraph(attributePaths = "roles")
    Optional<User> findById(Long id);

    @EntityGraph(attributePaths = "roles")
    Optional<User> findByEmail(String email);

    @EntityGraph(attributePaths = "roles")
    Optional<User> findByUsername(String username);

    @EntityGraph(attributePaths = "roles")
    @Query("SELECT u FROM User u WHERE u.username LIKE %:keyword% OR u.email LIKE %:keyword%")
    List<User> searchByKeyword(@Param("keyword") String keyword);

    @Query("""
            SELECT CASE
                WHEN COUNT(u) > 0
                THEN true ELSE false END
            FROM User AS u JOIN u.roles AS r
            WHERE r.name = :roleName
            """)
    boolean existsByRolesName(URole roleName);

    @Query("""
            SELECT COUNT(DISTINCT u)
            FROM User AS u JOIN u.roles AS r
            WHERE r.name IN :roleNames AND u.isActive = :active
            """)
    long countByRolesNameInAndActive(@Param("roleNames") Collection<URole> roleNames,
            @Param("active") boolean active);
}
