package com.facochico.edu.repository.quiz;

import com.facochico.edu.domain.course.ModuleEntity;
import com.facochico.edu.domain.course.dto.CourseOwnership;
import com.facochico.edu.domain.course.exception.CurriculumItemNotFoundException;
import com.facochico.edu.domain.quiz.AnswerOptionEntity;
import com.facochico.edu.domain.quiz.QuestionEntity;
import com.facochico.edu.domain.quiz.QuizEntity;
import com.facochico.edu.domain.quiz.QuizSubmissionEntity;
import com.facochico.edu.domain.quiz.dto.QuizDefinitionView;
import com.facochico.edu.domain.quiz.dto.QuizDetails;
import com.facochico.edu.domain.quiz.dto.QuizQuestionKey;
import com.facochico.edu.domain.quiz.dto.QuizScore;
import com.facochico.edu.domain.quiz.dto.QuizSubmissionView;
import com.facochico.edu.domain.quiz.dto.QuizView;
import com.facochico.edu.domain.quiz.dto.QuizView.OptionView;
import com.facochico.edu.domain.quiz.dto.QuizView.QuestionView;
import com.facochico.edu.domain.quiz.exception.DuplicateQuizException;
import com.facochico.edu.domain.quiz.exception.QuizInUseException;
import com.facochico.edu.domain.quiz.exception.QuizNotFoundException;
import com.facochico.edu.repository.course.SpringDataModuleRepository;
import com.facochico.edu.repository.user.SpringDataUserRepository;
import com.facochico.edu.util.persistence.ConstraintViolationUtil;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

import lombok.RequiredArgsConstructor;

import static com.facochico.edu.domain.quiz.QuizSubmissionEntity.QUIZ_FOREIGN_KEY;
import static java.util.stream.Collectors.toUnmodifiableSet;
import static lombok.AccessLevel.PACKAGE;

@Repository
@Transactional
@RequiredArgsConstructor(access = PACKAGE)
class JpaQuizRepository implements QuizRepository {
    private final SpringDataQuizRepository quizzes;
    private final SpringDataQuizSubmissionRepository submissions;
    private final SpringDataModuleRepository modules;
    private final SpringDataUserRepository users;

    @Override
    @Transactional(readOnly = true)
    public CourseOwnership findCourseForModule(long moduleId) {
        return toCourseOwnership(requireModule(moduleId));
    }

    @Override
    public CourseOwnership lockModule(long moduleId) {
        return modules.findForUpdate(moduleId)
            .map(JpaQuizRepository::toCourseOwnership)
            .orElseThrow(() -> new CurriculumItemNotFoundException("Module", moduleId));
    }

    @Override
    public QuizDefinitionView insertQuiz(long moduleId, QuizDetails details) {
        if (quizzes.existsByModuleId(moduleId)) {
            throw new DuplicateQuizException(moduleId);
        }

        final var quiz = quizzes.save(new QuizEntity(requireModule(moduleId), details));
        return toDefinitionView(quiz);
    }

    @Override
    @Transactional(readOnly = true)
    public QuizDefinitionView findDefinitionByModuleId(long moduleId) {
        return toDefinitionView(requireQuizByModuleId(moduleId));
    }

    @Override
    @Transactional(readOnly = true)
    public CourseOwnership findCourseForQuiz(long quizId) {
        return toCourseOwnership(requireQuiz(quizId).getModule());
    }

    @Override
    public CourseOwnership lockQuiz(long quizId) {
        return quizzes.findForUpdate(quizId)
            .map(quiz -> toCourseOwnership(quiz.getModule()))
            .orElseThrow(() -> quizNotFound(quizId));
    }

    @Override
    public QuizDefinitionView updateQuiz(long quizId, QuizDetails details) {
        final var quiz = loadQuestions(quizId);
        quiz.update(details);
        return toDefinitionView(quiz);
    }

    @Override
    public void deleteQuiz(long quizId) {
        final var quiz = requireQuiz(quizId);
        try {
            quizzes.delete(quiz);
            quizzes.flush();
        } catch (DataIntegrityViolationException exception) {
            if (ConstraintViolationUtil.violatesConstraint(exception, QUIZ_FOREIGN_KEY)) {
                throw new QuizInUseException("Quiz", quizId, exception);
            }
            throw exception;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public QuizView findQuizByModuleId(long moduleId) {
        return toQuizView(requireQuizByModuleId(moduleId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<QuizQuestionKey> findQuestionKeys(long quizId) {
        return loadQuestions(quizId).getQuestions().stream()
            .map(JpaQuizRepository::toQuestionKey)
            .toList();
    }

    @Override
    public QuizSubmissionView insertResult(long quizId, long studentId, QuizScore score, Instant takenAt) {
        final var quiz = requireQuiz(quizId);
        final var student = users.getReferenceById(studentId);
        final var submission = submissions.save(new QuizSubmissionEntity(quiz, student, score, takenAt));
        return toSubmissionView(submission);
    }

    @Override
    @Transactional(readOnly = true)
    public QuizSubmissionView findResultById(long id) {
        return submissions.findById(id)
            .map(JpaQuizRepository::toSubmissionView)
            .orElseThrow(() -> new QuizNotFoundException("Quiz result %d was not found".formatted(id)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<QuizSubmissionView> listResultsByQuiz(long quizId, int page, int size) {
        return submissions.findByQuizIdOrderByIdDesc(quizId, PageRequest.of(page, size)).stream()
            .map(JpaQuizRepository::toSubmissionView)
            .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<QuizSubmissionView> listResultsByStudent(long studentId, int page, int size) {
        return submissions.findByStudentIdOrderByIdDesc(studentId, PageRequest.of(page, size)).stream()
            .map(JpaQuizRepository::toSubmissionView)
            .toList();
    }

    private ModuleEntity requireModule(long moduleId) {
        return modules.findById(moduleId)
            .orElseThrow(() -> new CurriculumItemNotFoundException("Module", moduleId));
    }

    private QuizEntity requireQuizByModuleId(long moduleId) {
        return quizzes.findWithQuestionsByModuleId(moduleId)
            .orElseThrow(() -> new QuizNotFoundException("Module %d has no quiz".formatted(moduleId)));
    }

    private QuizEntity requireQuiz(long quizId) {
        return quizzes.findById(quizId)
            .orElseThrow(() -> quizNotFound(quizId));
    }

    private QuizEntity loadQuestions(long quizId) {
        return quizzes.findWithQuestionsById(quizId)
            .orElseThrow(() -> quizNotFound(quizId));
    }

    private static CourseOwnership toCourseOwnership(ModuleEntity module) {
        final var course = module.getCourse();
        return new CourseOwnership(course.getId(), course.getTeacher().getId());
    }

    private static QuizNotFoundException quizNotFound(long id) {
        return new QuizNotFoundException("Quiz %d was not found".formatted(id));
    }

    private static QuizDefinitionView toDefinitionView(QuizEntity quiz) {
        final var questions = quiz.getQuestions().stream()
            .map(QuestionEntity::toDetails)
            .toList();
        return new QuizDefinitionView(quiz.getId(), quiz.getModule().getId(), new QuizDetails(quiz.getTitle(), questions));
    }

    private static QuizView toQuizView(QuizEntity quiz) {
        final var questions = quiz.getQuestions().stream()
            .map(JpaQuizRepository::toQuestionView)
            .toList();
        return new QuizView(quiz.getId(), quiz.getModule().getId(), quiz.getTitle(), questions);
    }

    private static QuestionView toQuestionView(QuestionEntity question) {
        final var options = question.getOptions().stream()
            .map(option -> new OptionView(option.getId(), option.getText()))
            .toList();
        return new QuestionView(question.getId(), question.getText(), options);
    }

    private static QuizQuestionKey toQuestionKey(QuestionEntity question) {
        final var optionIds = question.getOptions().stream()
            .map(AnswerOptionEntity::getId)
            .collect(toUnmodifiableSet());
        final var correctOption = question.getOptions().stream()
            .filter(AnswerOptionEntity::isCorrect)
            .findFirst()
            .orElseThrow();
        return new QuizQuestionKey(question.getId(), optionIds, correctOption.getId());
    }

    private static QuizSubmissionView toSubmissionView(QuizSubmissionEntity submission) {
        return new QuizSubmissionView(
            submission.getId(), submission.getQuiz().getId(), submission.getStudent().getId(),
            submission.getScore(), submission.getMaxScore(), submission.getTakenAt()
        );
    }
}
