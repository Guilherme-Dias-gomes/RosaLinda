package br.com.loja.erp.user;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    @Query("select u from User u where lower(u.email) = lower(:email)")
    Optional<User> findByEmailIgnoreCase(@Param("email") String email);

    @Query("select count(u) > 0 from User u where lower(u.email) = lower(:email) and (:excludeId is null or u.id <> :excludeId)")
    boolean emailInUse(@Param("email") String email, @Param("excludeId") Long excludeId);

    @Query("""
            select u from User u
            where (:q is null or lower(u.name) like lower(concat('%', cast(:q as string), '%'))
                   or lower(u.email) like lower(concat('%', cast(:q as string), '%')))
            """)
    Page<User> search(@Param("q") String q, Pageable pageable);

    long countByRoleAndActiveTrue(Role role);
}
