package com.facochico.edu.config.demo;

import com.facochico.edu.domain.user.dto.UserSummary;
import com.facochico.edu.service.course.CourseService;
import com.facochico.edu.service.enrollment.EnrollmentService;
import com.facochico.edu.service.homework.HomeworkService;
import com.facochico.edu.service.quiz.QuizService;
import com.facochico.edu.service.user.UserService;
import com.facochico.edu.testutil.WithPostgres;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import lombok.RequiredArgsConstructor;

import static com.facochico.edu.domain.homework.SubmissionStatus.GRADED;
import static com.facochico.edu.domain.user.UserRole.STUDENT;
import static lombok.AccessLevel.PACKAGE;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@WithPostgres
@ActiveProfiles({"test", "demo"})
@RequiredArgsConstructor(access = PACKAGE, onConstructor_ = @Autowired)
class DemoDataInitializerTest {
    private final DemoDataInitializer initializer;
    private final UserService users;
    private final CourseService courses;
    private final EnrollmentService enrollments;
    private final HomeworkService homework;
    private final QuizService quizzes;

    @Test
    void shouldProvideReviewScenarioWhenDemoProfileStarts() {
        final var course = courses.listCourses(0, 10).getFirst();
        final var students = users.listUsers(STUDENT, 0, 10);
        final var anya = students.stream().filter(student -> student.name().equals("Аня")).findFirst().orElseThrow();
        final var misha = students.stream().filter(student -> student.name().equals("Мишаня")).findFirst().orElseThrow();

        final var graded = homework.listSubmissionsByStudent(anya.id(), 0, 10);
        final var attempts = quizzes.listResultsByStudent(anya.id(), 0, 10);
        final var mishaCourses = enrollments.listCourses(misha.id(), 0, 10);

        assertThat(course.title()).isEqualTo("Основы PostgreSQL");
        assertThat(graded).singleElement().satisfies(submission -> {
            assertThat(submission.status()).isEqualTo(GRADED);
            assertThat(submission.score()).isEqualTo(10);
        });
        assertThat(attempts).singleElement().satisfies(attempt -> assertThat(attempt.score()).isEqualTo(1));
        assertThat(mishaCourses).isEmpty();
    }

    @Test
    void shouldKeepExistingRecordsWhenDemoInitializationRunsAgain() {
        final var existingStudents = users.listUsers(STUDENT, 0, 10);
        final var existingCourses = courses.listCourses(0, 10);

        initializer.run(new DefaultApplicationArguments());

        assertThat(users.listUsers(STUDENT, 0, 10)).containsExactlyElementsOf(existingStudents);
        assertThat(courses.listCourses(0, 10)).containsExactlyElementsOf(existingCourses);
        assertThat(existingStudents).extracting(UserSummary::name).containsExactlyInAnyOrder("Аня", "Мишаня");
    }
}
