package com.facochico.edu.service.quiz;

import com.facochico.edu.domain.course.dto.CourseOwnership;
import com.facochico.edu.domain.quiz.dto.QuizDefinitionView;
import com.facochico.edu.domain.quiz.dto.QuizDetails;
import com.facochico.edu.domain.quiz.dto.QuizSubmissionView;
import com.facochico.edu.domain.quiz.dto.QuizView;
import com.facochico.edu.domain.quiz.exception.QuizAccessDeniedException;
import com.facochico.edu.domain.user.UserRole;
import com.facochico.edu.domain.user.exception.UserNotFoundException;
import com.facochico.edu.repository.course.EnrollmentRepository;
import com.facochico.edu.repository.quiz.QuizRepository;
import com.facochico.edu.repository.user.UserRepository;
import com.facochico.edu.util.PaginationValidationUtil;
import com.facochico.edu.util.quiz.QuizScoringUtil;
import com.facochico.edu.util.quiz.QuizValidationUtil;
import com.facochico.edu.util.user.UserValidationUtil;

import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import lombok.RequiredArgsConstructor;

import static com.facochico.edu.domain.user.UserRole.STUDENT;
import static java.time.temporal.ChronoUnit.MICROS;

@Transactional
@RequiredArgsConstructor
public class QuizService {
    private final QuizRepository quizzes;
    private final UserRepository users;
    private final EnrollmentRepository enrollments;
    private final Clock clock;

    public QuizDefinitionView createQuiz(long moduleId, long teacherId, QuizDetails details) {
        requireCourseTeacher(quizzes.lockModule(moduleId), teacherId);
        return quizzes.insertQuiz(moduleId, details);
    }

    @Transactional(readOnly = true)
    public QuizDefinitionView findDefinitionByModuleId(long moduleId, long teacherId) {
        final var quiz = quizzes.findDefinitionByModuleId(moduleId);
        requireCourseTeacher(quizzes.findCourseForModule(quiz.moduleId()), teacherId);
        return quiz;
    }

    public QuizDefinitionView updateQuiz(long quizId, long teacherId, QuizDetails details) {
        requireCourseTeacher(quizzes.lockQuiz(quizId), teacherId);
        return quizzes.updateQuiz(quizId, details);
    }

    public void deleteQuiz(long quizId, long teacherId) {
        requireCourseTeacher(quizzes.lockQuiz(quizId), teacherId);
        quizzes.deleteQuiz(quizId);
    }

    @Transactional(readOnly = true)
    public QuizView findQuizByModuleId(long moduleId, long studentId) {
        final var quiz = quizzes.findQuizByModuleId(moduleId);
        requireEnrolledStudent(quizzes.findCourseForModule(quiz.moduleId()), studentId, findRole(studentId));
        return quiz;
    }

    public QuizSubmissionView takeQuiz(long quizId, long studentId, Map<Long, Long> answers) {
        final var selectedOptions = QuizValidationUtil.copyAnswers(answers);
        final var takenAt = Instant.now(clock).truncatedTo(MICROS);
        final var course = quizzes.lockQuiz(quizId);
        final var role = users.lockRole(studentId).orElseThrow(() -> new UserNotFoundException(studentId));
        requireEnrolledStudent(course, studentId, role);

        final var result = QuizScoringUtil.score(quizzes.findQuestionKeys(quizId), selectedOptions);
        return quizzes.insertResult(quizId, studentId, result, takenAt);
    }

    @Transactional(readOnly = true)
    public QuizSubmissionView findResultById(long id, long actorId) {
        final var result = quizzes.findResultById(id);
        final var role = findRole(actorId);
        if (role == STUDENT && result.studentId() == actorId) {
            return result;
        }

        if (!quizzes.findCourseForQuiz(result.quizId()).isTeacher(actorId, role)) {
            throw new QuizAccessDeniedException("Only the submitting student or course teacher may view the quiz result");
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<QuizSubmissionView> listResultsByQuiz(long quizId, long teacherId, int page, int size) {
        PaginationValidationUtil.requirePage(page, size);
        requireCourseTeacher(quizzes.findCourseForQuiz(quizId), teacherId);
        return quizzes.listResultsByQuiz(quizId, page, size);
    }

    @Transactional(readOnly = true)
    public List<QuizSubmissionView> listResultsByStudent(long studentId, int page, int size) {
        PaginationValidationUtil.requirePage(page, size);
        UserValidationUtil.requireStudent(findRole(studentId));
        return quizzes.listResultsByStudent(studentId, page, size);
    }

    private void requireCourseTeacher(CourseOwnership course, long teacherId) {
        if (!course.isTeacher(teacherId, findRole(teacherId))) {
            throw new QuizAccessDeniedException("Only the course teacher may manage its quizzes and results");
        }
    }

    private void requireEnrolledStudent(CourseOwnership course, long studentId, UserRole role) {
        UserValidationUtil.requireStudent(role);
        if (enrollments.findEnrollment(course.courseId(), studentId).isEmpty()) {
            throw new QuizAccessDeniedException("Only enrolled students may take or view the quiz");
        }
    }

    private UserRole findRole(long userId) {
        return users.findRole(userId).orElseThrow(() -> new UserNotFoundException(userId));
    }
}
