package com.facochico.edu.repository.user;

import com.facochico.edu.domain.user.UserEntity;
import com.facochico.edu.domain.user.UserRole;
import com.facochico.edu.domain.user.dto.UserSummary;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

import static jakarta.persistence.LockModeType.PESSIMISTIC_READ;
import static jakarta.persistence.LockModeType.PESSIMISTIC_WRITE;

public interface SpringDataUserRepository extends JpaRepository<UserEntity, Long> {

    @EntityGraph(attributePaths = "profile")
    Optional<UserEntity> findWithProfileById(long id);

    @Lock(PESSIMISTIC_WRITE)
    @Query("select u from UserEntity u where u.id = :id")
    Optional<UserEntity> findForUpdate(@Param("id") long id);

    @Lock(PESSIMISTIC_READ)
    @Query("select u from UserEntity u where u.id = :id")
    Optional<UserEntity> findForRoleCheck(@Param("id") long id);

    @Query("select count(c) > 0 from CourseEntity c where c.teacher.id = :id")
    boolean teachesCourses(@Param("id") long id);

    @Query("""
        select count(u) > 0
        from UserEntity u
        where u.id = :id and (
            exists (select 1 from EnrollmentEntity e where e.student.id = u.id)
            or exists (select 1 from CourseReviewEntity r where r.student.id = u.id)
            or exists (select 1 from SubmissionEntity s where s.student.id = u.id)
            or exists (select 1 from QuizSubmissionEntity q where q.student.id = u.id)
        )
        """)
    boolean hasStudentActivity(@Param("id") long id);

    List<UserSummary> findAllProjectedByOrderById(Pageable pageable);

    List<UserSummary> findByRoleOrderById(UserRole role, Pageable pageable);
}
