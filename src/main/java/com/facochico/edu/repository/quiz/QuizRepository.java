package com.facochico.edu.repository.quiz;

import com.facochico.edu.domain.course.dto.CourseOwnership;
import com.facochico.edu.domain.quiz.dto.QuizDefinitionView;
import com.facochico.edu.domain.quiz.dto.QuizDetails;
import com.facochico.edu.domain.quiz.dto.QuizQuestionKey;
import com.facochico.edu.domain.quiz.dto.QuizScore;
import com.facochico.edu.domain.quiz.dto.QuizSubmissionView;
import com.facochico.edu.domain.quiz.dto.QuizView;

import java.time.Instant;
import java.util.List;

public interface QuizRepository {

    CourseOwnership findCourseForModule(long moduleId);

    CourseOwnership lockModule(long moduleId);

    QuizDefinitionView insertQuiz(long moduleId, QuizDetails details);

    QuizDefinitionView findDefinitionByModuleId(long moduleId);

    CourseOwnership findCourseForQuiz(long quizId);

    CourseOwnership lockQuiz(long quizId);

    QuizDefinitionView updateQuiz(long quizId, QuizDetails details);

    void deleteQuiz(long quizId);

    QuizView findQuizByModuleId(long moduleId);

    List<QuizQuestionKey> findQuestionKeys(long quizId);

    QuizSubmissionView insertResult(long quizId, long studentId, QuizScore score, Instant takenAt);

    QuizSubmissionView findResultById(long id);

    List<QuizSubmissionView> listResultsByQuiz(long quizId, int page, int size);

    List<QuizSubmissionView> listResultsByStudent(long studentId, int page, int size);
}
