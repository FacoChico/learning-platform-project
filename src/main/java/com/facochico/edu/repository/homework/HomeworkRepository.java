package com.facochico.edu.repository.homework;

import com.facochico.edu.domain.course.dto.CourseOwnership;
import com.facochico.edu.domain.homework.dto.AssignmentDetails;
import com.facochico.edu.domain.homework.dto.AssignmentView;
import com.facochico.edu.domain.homework.dto.SubmissionView;

import java.time.Instant;
import java.util.List;

public interface HomeworkRepository {

    CourseOwnership findCourseForLesson(long lessonId);

    AssignmentView insertAssignment(long lessonId, AssignmentDetails details);

    AssignmentView findAssignment(long id);

    List<AssignmentView> listAssignments(long lessonId, int page, int size);

    AssignmentView lockAssignment(long id);

    AssignmentView updateAssignment(long id, AssignmentDetails details);

    void deleteAssignment(long id);

    SubmissionView insertSubmission(long assignmentId, long studentId, String content, Instant submittedAt);

    SubmissionView findSubmission(long id);

    long findSubmissionAssignmentId(long id);

    SubmissionView gradeSubmission(long id, int score, String feedback);

    List<SubmissionView> listSubmissionsByAssignment(long assignmentId, int page, int size);

    List<SubmissionView> listSubmissionsByStudent(long studentId, int page, int size);
}
