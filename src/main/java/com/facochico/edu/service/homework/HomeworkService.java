package com.facochico.edu.service.homework;

import com.facochico.edu.domain.course.dto.CourseOwnership;
import com.facochico.edu.domain.homework.dto.AssignmentDetails;
import com.facochico.edu.domain.homework.dto.AssignmentView;
import com.facochico.edu.domain.homework.dto.SubmissionView;
import com.facochico.edu.domain.homework.exception.HomeworkAccessDeniedException;
import com.facochico.edu.domain.user.UserRole;
import com.facochico.edu.domain.user.exception.UserNotFoundException;
import com.facochico.edu.repository.course.EnrollmentRepository;
import com.facochico.edu.repository.homework.HomeworkRepository;
import com.facochico.edu.repository.user.UserRepository;
import com.facochico.edu.util.PaginationValidationUtil;
import com.facochico.edu.util.homework.HomeworkValidationUtil;
import com.facochico.edu.util.user.UserValidationUtil;

import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import lombok.RequiredArgsConstructor;

import static com.facochico.edu.domain.user.UserRole.STUDENT;
import static java.time.temporal.ChronoUnit.MICROS;

@Transactional
@RequiredArgsConstructor
public class HomeworkService {
    private final HomeworkRepository homework;
    private final UserRepository users;
    private final EnrollmentRepository enrollments;
    private final Clock clock;

    public AssignmentView createAssignment(long lessonId, long teacherId, AssignmentDetails details) {
        requireCourseTeacher(homework.findCourseForLesson(lessonId), teacherId);
        return homework.insertAssignment(lessonId, details);
    }

    @Transactional(readOnly = true)
    public AssignmentView findAssignment(long id, long actorId) {
        final var assignment = homework.findAssignment(id);
        requireAssignmentAccess(homework.findCourseForLesson(assignment.lessonId()), actorId);
        return assignment;
    }

    @Transactional(readOnly = true)
    public List<AssignmentView> listAssignments(long lessonId, long actorId, int page, int size) {
        PaginationValidationUtil.requirePage(page, size);
        requireAssignmentAccess(homework.findCourseForLesson(lessonId), actorId);
        return homework.listAssignments(lessonId, page, size);
    }

    public AssignmentView updateAssignment(long id, long teacherId, AssignmentDetails details) {
        requireCourseTeacherForLockedAssignment(id, teacherId);
        return homework.updateAssignment(id, details);
    }

    public void deleteAssignment(long id, long teacherId) {
        requireCourseTeacherForLockedAssignment(id, teacherId);
        homework.deleteAssignment(id);
    }

    public SubmissionView submit(long assignmentId, long studentId, String content) {
        HomeworkValidationUtil.requireSubmissionContent(content);
        final var submittedAt = Instant.now(clock).truncatedTo(MICROS);
        final var assignment = homework.lockAssignment(assignmentId);
        final var role = users.lockRole(studentId).orElseThrow(() -> new UserNotFoundException(studentId));
        UserValidationUtil.requireStudent(role);
        final var course = homework.findCourseForLesson(assignment.lessonId());
        if (enrollments.findEnrollment(course.courseId(), studentId).isEmpty()) {
            throw new HomeworkAccessDeniedException("Only enrolled students may access assignments");
        }

        return homework.insertSubmission(assignmentId, studentId, content, submittedAt);
    }

    @Transactional(readOnly = true)
    public SubmissionView findSubmission(long id, long actorId) {
        final var submission = homework.findSubmission(id);
        final var role = findRole(actorId);
        if (role == STUDENT && submission.studentId() == actorId) {
            return submission;
        }

        final var assignment = homework.findAssignment(submission.assignmentId());
        final var course = homework.findCourseForLesson(assignment.lessonId());
        if (!course.isTeacher(actorId, role)) {
            throw new HomeworkAccessDeniedException("Only the submitting student or course teacher may access the submission");
        }
        return submission;
    }

    public SubmissionView gradeSubmission(long id, long teacherId, int score, String feedback) {
        final var assignmentId = homework.findSubmissionAssignmentId(id);
        requireCourseTeacherForLockedAssignment(assignmentId, teacherId);
        return homework.gradeSubmission(id, score, feedback);
    }

    @Transactional(readOnly = true)
    public List<SubmissionView> listSubmissionsByAssignment(long assignmentId, long teacherId, int page, int size) {
        PaginationValidationUtil.requirePage(page, size);
        final var assignment = homework.findAssignment(assignmentId);
        requireCourseTeacher(homework.findCourseForLesson(assignment.lessonId()), teacherId);
        return homework.listSubmissionsByAssignment(assignmentId, page, size);
    }

    @Transactional(readOnly = true)
    public List<SubmissionView> listSubmissionsByStudent(long studentId, int page, int size) {
        PaginationValidationUtil.requirePage(page, size);
        UserValidationUtil.requireStudent(findRole(studentId));
        return homework.listSubmissionsByStudent(studentId, page, size);
    }

    private void requireCourseTeacherForLockedAssignment(long assignmentId, long teacherId) {
        final var assignment = homework.lockAssignment(assignmentId);
        requireCourseTeacher(homework.findCourseForLesson(assignment.lessonId()), teacherId);
    }

    private void requireCourseTeacher(CourseOwnership course, long teacherId) {
        if (!course.isTeacher(teacherId, findRole(teacherId))) {
            throw new HomeworkAccessDeniedException("Only the course teacher may manage homework");
        }
    }

    private void requireAssignmentAccess(CourseOwnership course, long actorId) {
        final var role = findRole(actorId);
        final var isCourseTeacher = course.isTeacher(actorId, role);
        final var isEnrolledStudent = role == STUDENT && enrollments.findEnrollment(course.courseId(), actorId).isPresent();
        if (!isCourseTeacher && !isEnrolledStudent) {
            throw new HomeworkAccessDeniedException("Only the course teacher or an enrolled student may access assignments");
        }
    }

    private UserRole findRole(long userId) {
        return users.findRole(userId).orElseThrow(() -> new UserNotFoundException(userId));
    }
}
