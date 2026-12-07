package com.studyrooms.user.repository;

import com.studyrooms.user.entity.User;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

    Optional<User> findByEmail(String email);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    /** Username search for starting a direct message. */
    @Query("""
            select u from User u
            where u.id <> :excludeId
              and lower(u.username) like lower(concat('%', :query, '%'))
            order by u.username
            """)
    List<User> searchByUsername(@Param("query") String query,
                                @Param("excludeId") Long excludeId,
                                Pageable pageable);
}
