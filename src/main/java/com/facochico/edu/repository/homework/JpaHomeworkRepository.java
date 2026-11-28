package com.facochico.edu.repository.homework;

import com.facochico.edu.domain.course.LessonEntity;
import com.facochico.edu.domain.course.dto.CourseOwnership;
import com.facochico.edu.domain.course.exception.CurriculumItemNotFoundException;
import com.facochico.edu.domain.homework.AssignmentEntity;
import com.facochico.edu.domain.homework.SubmissionEntity;
import com.facochico.edu.domain.homework.dto.AssignmentDetails;
import com.facochico.edu.domain.homework.dto.AssignmentView;
import com.facochico.edu.domain.homework.dto.SubmissionView;
import com.facochico.edu.domain.homework.exception.DuplicateSubmissionException;
import com.facochico.edu.domain.homework.exception.HomeworkInUseException;
import com.facochico.edu.domain.homework.exception.HomeworkNotFoundException;
import com.facochico.edu.domain.user.UserEntity;
import com.facochico.edu.util.persistence.ConstraintViolationUtil;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

import jakarta.persistence.EntityManager;

import lombok.RequiredArgsConstructor;

import static com.facochico.edu.domain.homework.SubmissionEntity.ASSIGNMENT_FOREIGN_KEY;
import static com.facochico.edu.domain.homework.SubmissionEntity.ASSIGNMENT_STUDENT_UNIQUE;
import static lombok.AccessLevel.PACKAGE;

@Repository
@Transactional
@RequiredArgsConstructor(access = PACKAGE)
class JpaHomeworkRepository implements HomeworkRepository {
    private final SpringDataAssignmentRepository assignments;
    private final SpringDataSubmissionRepository submissions;
    private final EntityManager entityManager;

    @Override
    @Transactional(readOnly = true)
    public CourseOwnership findCourseForLesson(long lessonId) {
        final var course = requireLesson(lessonId).getModule().getCourse();
        return new CourseOwnership(course.getId(), course.getTeacher().getId());
    }

    @Override
    public AssignmentView insertAssignment(long lessonId, AssignmentDetails details) {
        final var lesson = requireLesson(lessonId);
        final var assignment = assignments.save(new AssignmentEntity(lesson, details));
        return toAssignmentView(assignment);
    }

    @Override
    @Transactional(readOnly = true)
    public AssignmentView findAssignment(long id) {
        return toAssignmentView(requireAssignment(id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AssignmentView> listAssignments(long lessonId, int page, int size) {
        return assignments.findByLessonIdOrderById(lessonId, PageRequest.of(page, size)).stream()
            .map(JpaHomeworkRepository::toAssignmentView)
            .toList();
    }

    @Override
    public AssignmentView lockAssignment(long id) {
        return assignments.findForUpdate(id)
            .map(JpaHomeworkRepository::toAssignmentView)
            .orElseThrow(() -> new HomeworkNotFoundException("Assignment", id));
    }

    @Override
    public AssignmentView updateAssignment(long id, AssignmentDetails details) {
        final var assignment = requireAssignment(id);
        final var highestScore = submissions.findHighestScore(id).orElse(0);
        assignment.update(details, highestScore);
        return toAssignmentView(assignment);
    }

    @Override
    public void deleteAssignment(long id) {
        final var assignment = requireAssignment(id);
        try {
            assignments.delete(assignment);
            assignments.flush();
        } catch (DataIntegrityViolationException exception) {
            if (ConstraintViolationUtil.violatesConstraint(exception, ASSIGNMENT_FOREIGN_KEY)) {
                throw new HomeworkInUseException("Assignment", id, exception);
            }
            throw exception;
        }
    }

    @Override
    public SubmissionView insertSubmission(long assignmentId, long studentId, String content, Instant submittedAt) {
        final var assignment = requireAssignment(assignmentId);
        final var student = entityManager.getReference(UserEntity.class, studentId);
        final var submission = new SubmissionEntity(assignment, student, submittedAt, content);

        try {
            return toSubmissionView(submissions.saveAndFlush(submission));
        } catch (DataIntegrityViolationException exception) {
            if (ConstraintViolationUtil.violatesConstraint(exception, ASSIGNMENT_STUDENT_UNIQUE)) {
                throw new DuplicateSubmissionException(assignmentId, studentId, exception);
            }
            throw exception;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public SubmissionView findSubmission(long id) {
        return toSubmissionView(requireSubmission(id));
    }

    @Override
    @Transactional(readOnly = true)
    public long findSubmissionAssignmentId(long id) {
        return submissions.findAssignmentId(id)
            .orElseThrow(() -> new HomeworkNotFoundException("Submission", id));
    }

    @Override
    public SubmissionView gradeSubmission(long id, int score, String feedback) {
        final var submission = requireSubmission(id);
        submission.grade(score, feedback);
        return toSubmissionView(submission);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SubmissionView> listSubmissionsByAssignment(long assignmentId, int page, int size) {
        return submissions.findByAssignmentIdOrderById(assignmentId, PageRequest.of(page, size)).stream()
            .map(JpaHomeworkRepository::toSubmissionView)
            .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SubmissionView> listSubmissionsByStudent(long studentId, int page, int size) {
        return submissions.findByStudentIdOrderById(studentId, PageRequest.of(page, size)).stream()
            .map(JpaHomeworkRepository::toSubmissionView)
            .toList();
    }

    private LessonEntity requireLesson(long lessonId) {
        final var lesson = entityManager.find(LessonEntity.class, lessonId);
        if (lesson == null) {
            throw new CurriculumItemNotFoundException("Lesson", lessonId);
        }
        return lesson;
    }

    private AssignmentEntity requireAssignment(long id) {
        return assignments.findById(id)
            .orElseThrow(() -> new HomeworkNotFoundException("Assignment", id));
    }

    private SubmissionEntity requireSubmission(long id) {
        return submissions.findById(id)
            .orElseThrow(() -> new HomeworkNotFoundException("Submission", id));
    }

    private static AssignmentView toAssignmentView(AssignmentEntity assignment) {
        final var details = new AssignmentDetails(
            assignment.getTitle(), assignment.getDescription(), assignment.getDueAt(), assignment.getMaxScore()
        );
        return new AssignmentView(assignment.getId(), assignment.getLesson().getId(), details);
    }

    private static SubmissionView toSubmissionView(SubmissionEntity submission) {
        return new SubmissionView(
            submission.getId(), submission.getAssignment().getId(), submission.getStudent().getId(),
            submission.getSubmittedAt(), submission.getContent(), submission.getStatus(), submission.getScore(),
            submission.getFeedback()
        );
    }
}
