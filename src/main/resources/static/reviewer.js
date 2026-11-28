const picker = document.querySelector("#course-picker");
const pickerFields = picker.querySelector("fieldset");
const studentSelect = document.querySelector("#student");
const courseSelect = document.querySelector("#course");
const catalogMessage = document.querySelector("#catalog-message");
const workspace = document.querySelector("#workspace");
const dateFormat = new Intl.DateTimeFormat("ru-RU", {dateStyle: "medium", timeStyle: "short"});

picker.addEventListener("change", () => {
    workspace.replaceChildren();
    showMessage(catalogMessage, "");
});

picker.addEventListener("submit", (event) => {
    event.preventDefault();
    const studentId = studentSelect.value;
    const courseId = courseSelect.value;
    workspace.replaceChildren();

    withFeedback(pickerFields, catalogMessage, async () => {
        const [course, enrollment] = await Promise.all([
                                                           request(`/courses/${courseId}`),
                                                           request(`/courses/${courseId}/enrollments/${studentId}`, {allowMissing: true}),
                                                       ]);
        workspace.replaceChildren(renderCourse(course, studentId, enrollment), renderHistory(studentId));
    });
});

loadCatalog();

async function loadCatalog() {
    try {
        const [students, courses] = await Promise.all([listAll("/users?role=STUDENT"), listAll("/courses")]);
        studentSelect.append(...students.map((student) => new Option(student.name, student.id)));
        courseSelect.append(...courses.map((course) => new Option(course.title, course.id)));

        const missing = [];
        if (students.length === 0) {
            missing.push("студента");
        }
        if (courses.length === 0) {
            missing.push("курс");
        }
        pickerFields.disabled = missing.length > 0;
        showMessage(catalogMessage, missing.length ? `Добавьте через API ${missing.join(" и ")}, затем обновите страницу.` : "");
    } catch (error) {
        showMessage(catalogMessage, error.message, true);
    }
}

function renderCourse(course, studentId, enrollment) {
    const section = element("section", undefined, "panel");
    const enrollmentMessage = statusMessage();
    const feedback = statusMessage();
    const program = element("div", undefined, "resource");
    const enrollButton = actionButton("Записаться на курс", feedback, async () => {
        const created = await request(`/courses/${course.id}/enrollments`, {method: "POST", studentId});
        showEnrollment(created);
        return "Запись оформлена.";
    });

    section.append(element("h2", course.title), element("p", course.category.name, "meta"));
    if (course.description) {
        section.append(element("p", course.description, "lesson-text"));
    }
    section.append(enrollmentMessage, enrollButton, feedback, program);
    showEnrollment(enrollment);
    return section;

    function showEnrollment(current) {
        const enrolled = current !== null;
        const message = current?.status === "COMPLETED" ? "Курс завершён." : "Есть запись на курс.";
        showMessage(enrollmentMessage, enrolled ? message : "Записи на курс пока нет.");
        enrollButton.hidden = enrolled;

        program.replaceChildren(element("h3", "Программа курса"));
        if (course.modules.length === 0) {
            program.append(element("p", "В курсе пока нет модулей."));
        }
        for (const module of course.modules) {
            program.append(renderModule(module, enrolled ? studentId : null));
        }
    }
}

function renderModule(module, studentId) {
    const details = element("details");
    details.append(element("summary", module.details.title));
    if (module.details.description) {
        details.append(element("p", module.details.description, "lesson-text"));
    }
    for (const lesson of module.lessons) {
        details.append(renderLesson(lesson, studentId));
    }
    if (studentId !== null) {
        details.append(resourcePanel("Открыть тест", async () => {
            const quiz = await request(`/modules/${module.id}/quiz`, {studentId, allowMissing: true});
            return quiz === null ? element("p", "В модуле нет теста.") : renderQuiz(quiz, studentId);
        }));
    }
    return details;
}

function renderLesson(lesson, studentId) {
    const details = element("details");
    details.append(element("summary", lesson.details.title));
    if (lesson.details.content) {
        details.append(element("p", lesson.details.content, "lesson-text"));
    }
    if (lesson.details.videoUrl) {
        const url = URL.canParse(lesson.details.videoUrl) ? new URL(lesson.details.videoUrl) : null;
        if (url && (url.protocol === "http:" || url.protocol === "https:")) {
            const link = element("a", "Видео к уроку");
            link.href = url.href;
            details.append(link);
        }
    }
    if (studentId !== null) {
        details.append(resourcePanel("Показать задания", () => renderHomework(lesson.id, studentId)));
    }
    return details;
}

async function renderHomework(lessonId, studentId) {
    const [assignments, submissions] = await Promise.all([
                                                             listAll(`/lessons/${lessonId}/assignments`, studentId),
                                                             listAll("/submissions", studentId),
                                                         ]);
    if (assignments.length === 0) {
        return element("p", "У урока нет заданий.");
    }

    const byAssignment = new Map(submissions.map((submission) => [submission.assignmentId, submission]));
    const list = document.createDocumentFragment();
    for (const assignment of assignments) {
        const item = element("article", undefined, "assignment");
        const {title, description, maxScore, dueAt} = assignment.details;
        item.append(element("h4", title));
        if (description) {
            item.append(element("p", description, "lesson-text"));
        }
        item.append(element("p", `Приём до ${formatDate(dueAt)} · Максимум ${maxScore} баллов`, "meta"));

        const submitted = byAssignment.get(assignment.id);
        item.append(submitted ? renderSubmission(submitted) : submissionForm(assignment.id, studentId));
        list.append(item);
    }
    return list;
}

function submissionForm(assignmentId, studentId) {
    const section = element("div");
    const form = element("form");
    const label = element("label", "Текст решения", "answer-field");
    const content = element("textarea");
    const button = element("button", "Отправить решение", "actions");
    const feedback = statusMessage();
    content.required = true;
    button.type = "submit";
    label.append(content);
    form.append(label, button);
    section.append(form, feedback);

    form.addEventListener("submit", (event) => {
        event.preventDefault();
        withFeedback(button, feedback, async () => {
            if (!content.value.trim()) {
                throw new Error("Введите текст решения.");
            }
            const saved = await request(`/assignments/${assignmentId}/submissions`, {
                method: "POST", studentId, body: {content: content.value},
            });
            form.replaceWith(renderSubmission(saved));
            return "Решение отправлено.";
        });
    });
    return section;
}

function renderSubmission(submission) {
    const block = element("div");
    const state = submission.status === "GRADED" ? `Оценка — ${submission.score}` : "На проверке";
    block.append(
        element("p", `${state} · ${formatDate(submission.submittedAt)}`, "meta"),
        element("p", submission.content, "lesson-text"),
    );
    if (submission.feedback) {
        block.append(element("p", `Комментарий преподавателя — ${submission.feedback}`));
    }
    return block;
}

function renderQuiz(quiz, studentId) {
    const form = element("form");
    const button = element("button", "Отправить ответы");
    const feedback = statusMessage();
    button.type = "submit";
    form.append(element("h4", quiz.title));
    for (const question of quiz.questions) {
        const group = element("fieldset", undefined, "quiz-question");
        group.append(element("legend", question.text));
        for (const option of question.options) {
            const label = element("label");
            const choice = element("input");
            choice.type = "radio";
            choice.name = String(question.id);
            choice.value = String(option.id);
            choice.required = true;
            label.append(choice, document.createTextNode(option.text));
            group.append(label);
        }
        form.append(group);
    }
    form.append(button, feedback);

    form.addEventListener("submit", (event) => {
        event.preventDefault();
        const answers = Object.fromEntries(Array.from(new FormData(form), ([id, option]) => [id, Number(option)]));
        withFeedback(button, feedback, async () => {
            const result = await request(`/quizzes/${quiz.id}/results`, {method: "POST", studentId, body: {answers}});
            return `Результат попытки — ${result.score} из ${result.maxScore}.`;
        });
    });
    return form;
}

function renderHistory(studentId) {
    const section = element("section", undefined, "panel");
    section.append(element("h2", "Мои результаты"), resourcePanel("Загрузить результаты", async () => {
        const [submissions, attempts] = await Promise.all([listAll("/submissions", studentId), listAll("/quiz-results", studentId)]);
        const history = document.createDocumentFragment();
        history.append(
            element("h3", "Домашние работы"),
            historyList(submissions, "Пока нет сданных работ.", (submission) => {
                const summary = renderSubmission(submission);
                summary.prepend(element("strong", `Задание №${submission.assignmentId}`));
                return summary;
            }),
            element("h3", "Попытки прохождения тестов"),
            historyList(attempts, "Пока нет попыток.", (attempt) => document.createTextNode(
                `Тест №${attempt.quizId} · ${attempt.score} из ${attempt.maxScore} · ${formatDate(attempt.takenAt)}`,
            )),
        );
        return history;
    }, {repeatable: true}));
    return section;
}

function historyList(items, emptyMessage, render) {
    if (items.length === 0) {
        return element("p", emptyMessage);
    }
    const list = element("ul", undefined, "history-list");
    for (const item of items) {
        const row = element("li");
        row.append(render(item));
        list.append(row);
    }
    return list;
}

function resourcePanel(label, load, {repeatable = false} = {}) {
    const box = element("div", undefined, "resource");
    const feedback = statusMessage();
    const content = element("div");
    const button = actionButton(label, feedback, async () => {
        content.replaceChildren(await load());
        content.classList.add("resource");
        if (!repeatable) {
            button.hidden = true;
            content.tabIndex = -1;
            content.focus();
        }
    });
    box.append(button, feedback, content);
    return box;
}

function actionButton(label, feedback, action) {
    const button = element("button", label);
    button.type = "button";
    button.addEventListener("click", () => withFeedback(button, feedback, action));
    return button;
}

async function withFeedback(control, feedback, action) {
    control.disabled = true;
    showMessage(feedback, "Выполняется запрос…");
    try {
        showMessage(feedback, (await action()) ?? "");
    } catch (error) {
        showMessage(feedback, error.message, true);
    } finally {
        control.disabled = false;
    }
}

async function listAll(path, studentId) {
    const items = [];
    const pageSize = 100;
    const separator = path.includes("?") ? "&" : "?";
    for (let page = 0; ; page += 1) {
        const batch = await request(`${path}${separator}page=${page}&size=${pageSize}`, {studentId});
        items.push(...batch);
        if (batch.length < pageSize) {
            return items;
        }
    }
}

async function request(path, {studentId, method = "GET", body, allowMissing = false} = {}) {
    const headers = {Accept: "application/json, application/problem+json"};
    if (studentId) {
        headers["X-User-Id"] = studentId;
    }
    if (body !== undefined) {
        headers["Content-Type"] = "application/json";
    }

    let response;
    try {
        response = await fetch(`/api/v1${path}`, {method, headers, body: JSON.stringify(body)});
    } catch {
        throw new Error("Не удалось связаться с сервером.");
    }
    if (response.status === 404 && allowMissing) {
        return null;
    }
    if (!response.ok) {
        const problem = await response.json().catch(() => null);
        const detail = problem?.detail ? ` — ${problem.detail}` : "";
        throw new Error(`Ошибка ${response.status}${detail}`);
    }
    return response.json();
}

function formatDate(value) {
    return dateFormat.format(new Date(value));
}

function statusMessage() {
    const message = element("p", undefined, "status");
    message.setAttribute("role", "status");
    return message;
}

function showMessage(message, text, error = false) {
    message.textContent = text;
    message.toggleAttribute("data-error", error);
}

function element(tag, text, className) {
    const node = document.createElement(tag);
    if (text !== undefined) {
        node.textContent = text;
    }
    if (className) {
        node.className = className;
    }
    return node;
}
