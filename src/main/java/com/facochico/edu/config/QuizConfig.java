package com.facochico.edu.config;

import com.facochico.edu.repository.course.EnrollmentRepository;
import com.facochico.edu.repository.quiz.QuizRepository;
import com.facochico.edu.repository.user.UserRepository;
import com.facochico.edu.service.quiz.QuizService;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
class QuizConfig {

    @Bean
    static QuizService quizService(QuizRepository quizzes,
                                   UserRepository users,
                                   EnrollmentRepository enrollments,
                                   Clock clock) {
        return new QuizService(quizzes, users, enrollments, clock);
    }
}
