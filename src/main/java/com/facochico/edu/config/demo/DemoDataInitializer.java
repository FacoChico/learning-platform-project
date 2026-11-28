package com.facochico.edu.config.demo;

import com.facochico.edu.domain.course.dto.CourseDetails;
import com.facochico.edu.domain.course.dto.CourseReviewDetails;
import com.facochico.edu.domain.course.dto.LessonDetails;
import com.facochico.edu.domain.course.dto.ModuleDetails;
import com.facochico.edu.domain.homework.dto.AssignmentDetails;
import com.facochico.edu.domain.quiz.dto.QuizDetails;
import com.facochico.edu.domain.quiz.dto.QuizDetails.OptionDetails;
import com.facochico.edu.domain.quiz.dto.QuizDetails.QuestionDetails;
import com.facochico.edu.domain.user.Profile;
import com.facochico.edu.domain.user.UserDetails;
import com.facochico.edu.service.course.CourseReviewService;
import com.facochico.edu.service.course.CourseService;
import com.facochico.edu.service.enrollment.EnrollmentService;
import com.facochico.edu.service.homework.HomeworkService;
import com.facochico.edu.service.quiz.QuizService;
import com.facochico.edu.service.user.UserService;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;

import static com.facochico.edu.domain.user.UserRole.STUDENT;
import static com.facochico.edu.domain.user.UserRole.TEACHER;
import static java.time.temporal.ChronoUnit.DAYS;

@Component
@org.springframework.context.annotation.Profile("demo")
@RequiredArgsConstructor
class DemoDataInitializer implements ApplicationRunner {
    private final UserService users;
    private final CourseService courses;
    private final EnrollmentService enrollments;
    private final CourseReviewService reviews;
    private final HomeworkService homework;
    private final QuizService quizzes;
    private final Clock clock;

    @Override
    @Transactional
    public void run(@NonNull ApplicationArguments arguments) {
        if (!users.listUsers(null, 0, 1).isEmpty()) {
            return;
        }

        final var teacher = users.create(new UserDetails("Таня", "tanya@example.org", TEACHER, null));
        users.create(new UserDetails("Мишаня", "misha@example.org", STUDENT, null));
        final var anya = users.create(new UserDetails(
            "Аня", "anya@example.org", STUDENT, new Profile("Изучает реляционные базы данных", null)
        ));

        final var category = courses.createCategory("Базы данных");
        final var tag = courses.createTag("SQL");
        final var course = courses.createCourse(new CourseDetails(
            "Основы PostgreSQL", "Запросы к таблицам и работа с результатами", category.id(), teacher.getId(), Set.of(tag.id())
        ));
        final var module = courses.addModule(course.id(), new ModuleDetails("Запросы SQL", "Выборка и фильтрация строк", 0));
        final var lesson = courses.addLesson(module.id(), new LessonDetails(
            "Выборка строк", "SELECT читает строки из таблицы, а WHERE отбирает строки по условию.", null, 0
        ));

        enrollments.enroll(course.id(), anya.getId());
        reviews.createReview(course.id(), anya.getId(), new CourseReviewDetails(5, "Понравилось задание про выборку строк"));
        addGradedHomework(lesson.id(), teacher.getId(), anya.getId());
        addQuizWithAttempt(module.id(), teacher.getId(), anya.getId());
    }

    private void addGradedHomework(long lessonId, long teacherId, long studentId) {
        final var assignment = homework.createAssignment(lessonId, teacherId, new AssignmentDetails(
            "Список студентов", "Выведите имена студентов третьего курса из таблицы students.", clock.instant().plus(30, DAYS), 10
        ));
        final var submission = homework.submit(assignment.id(), studentId, "SELECT name FROM students WHERE year = 3;");
        homework.gradeSubmission(submission.id(), teacherId, 10, "Условие фильтрации задано верно");
    }

    private void addQuizWithAttempt(long moduleId, long teacherId, long studentId) {
        final var choices = List.of(new OptionDetails("SELECT", true), new OptionDetails("DELETE", false));
        quizzes.createQuiz(moduleId, teacherId, new QuizDetails(
            "Основы выборки", List.of(new QuestionDetails("Какая команда читает строки таблицы?", choices))
        ));

        final var quiz = quizzes.findQuizByModuleId(moduleId, studentId);
        final var question = quiz.questions().getFirst();
        quizzes.takeQuiz(quiz.id(), studentId, Map.of(question.id(), question.options().getFirst().id()));
    }
}
