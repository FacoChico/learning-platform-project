package com.facochico.edu.repository.user;

import com.facochico.edu.domain.user.User;
import com.facochico.edu.domain.user.UserDetails;
import com.facochico.edu.domain.user.UserEntity;
import com.facochico.edu.domain.user.UserRole;
import com.facochico.edu.domain.user.dto.UserSummary;
import com.facochico.edu.domain.user.exception.EmailAlreadyInUseException;
import com.facochico.edu.domain.user.exception.UserRoleConflictException;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

import lombok.RequiredArgsConstructor;

import static com.facochico.edu.domain.user.UserEntity.EMAIL_CONSTRAINT;
import static com.facochico.edu.domain.user.UserRole.STUDENT;
import static com.facochico.edu.domain.user.UserRole.TEACHER;
import static lombok.AccessLevel.PACKAGE;

@Repository
@Transactional
@RequiredArgsConstructor(access = PACKAGE)
class JpaUserRepository implements UserRepository {
    private final SpringDataUserRepository users;

    @Override
    public User insert(UserDetails details) {
        final var user = users.save(new UserEntity(details));
        return flushAndMap(user);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<User> findById(long id) {
        return users.findWithProfileById(id)
            .map(UserEntity::toUser);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserRole> findRole(long id) {
        return users.findById(id).map(UserEntity::getRole);
    }

    @Override
    public Optional<UserRole> lockRole(long id) {
        return users.findForRoleCheck(id).map(UserEntity::getRole);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserSummary> listUsers(UserRole role, int page, int size) {
        final var pageable = PageRequest.of(page, size);
        return role == null
            ? users.findAllProjectedByOrderById(pageable)
            : users.findByRoleOrderById(role, pageable);
    }

    @Override
    public Optional<User> update(long id, UserDetails details) {
        return users.findForUpdate(id)
            .map(user -> {
                requireCompatibleRole(user, details.getRole());
                user.update(details);
                return flushAndMap(user);
            });
    }

    private void requireCompatibleRole(UserEntity user, UserRole role) {
        if (user.getRole() == role) {
            return;
        }

        if (role != TEACHER && users.teachesCourses(user.getId())) {
            throw new UserRoleConflictException("A user assigned to a course must remain a teacher");
        }
        if (role != STUDENT && users.hasStudentActivity(user.getId())) {
            throw new UserRoleConflictException("A user with student activity must remain a student");
        }
    }

    @Override
    public boolean deleteById(long id) {
        final var user = users.findWithProfileById(id);
        if (user.isEmpty()) {
            return false;
        }

        users.delete(user.get());
        return true;
    }

    private User flushAndMap(UserEntity user) {
        try {
            users.flush();
        } catch (DataIntegrityViolationException exception) {
            if (exception.getCause() instanceof ConstraintViolationException violation
                && EMAIL_CONSTRAINT.equals(violation.getConstraintName())) {
                throw new EmailAlreadyInUseException(exception);
            }
            throw exception;
        }

        return user.toUser();
    }
}
