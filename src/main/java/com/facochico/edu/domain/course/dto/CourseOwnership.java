package com.facochico.edu.domain.course.dto;

import com.facochico.edu.domain.user.UserRole;

import static com.facochico.edu.domain.user.UserRole.TEACHER;

public record CourseOwnership(long courseId, long teacherId) {

    public boolean isTeacher(long userId, UserRole role) {
        return teacherId == userId && role == TEACHER;
    }
}
