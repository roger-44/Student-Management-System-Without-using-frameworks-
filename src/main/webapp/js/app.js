const BASE_API_URL = resolveBaseApiUrl();
const STUDENTS_URL = BASE_API_URL + "/students";
const AUTH_URL = BASE_API_URL + "/auth";

const TOKEN_STORAGE_KEY = "sms_jwt_token";
const USER_STORAGE_KEY = "sms_auth_user";

let cachedStudents = [];
let authMode = "login";
const messageTimers = {};

function resolveBaseApiUrl() {
    const configured = (window.APP_CONFIG && window.APP_CONFIG.API_BASE_URL ? window.APP_CONFIG.API_BASE_URL : "")
        .trim()
        .replace(/\/+$/, "");
    if (configured) {
        return configured;
    }
    if (window.location.pathname.startsWith("/StudentManagementSystem/")) {
        return "/StudentManagementSystem";
    }
    return "";
}

function $(id) {
    return document.getElementById(id);
}

function escapeHtml(value) {
    return String(value)
        .replace(/&/g, "&amp;")
        .replace(/</g, "&lt;")
        .replace(/>/g, "&gt;")
        .replace(/"/g, "&quot;")
        .replace(/'/g, "&#39;");
}

function getToken() {
    return localStorage.getItem(TOKEN_STORAGE_KEY) || "";
}

function setSession(token, user) {
    localStorage.setItem(TOKEN_STORAGE_KEY, token);
    localStorage.setItem(USER_STORAGE_KEY, JSON.stringify(user));
}

function clearSession() {
    localStorage.removeItem(TOKEN_STORAGE_KEY);
    localStorage.removeItem(USER_STORAGE_KEY);
    cachedStudents = [];
}

function getStoredUser() {
    try {
        const raw = localStorage.getItem(USER_STORAGE_KEY);
        return raw ? JSON.parse(raw) : null;
    } catch (e) {
        return null;
    }
}

function showBoxMessage(elementId, text, type) {
    const box = $(elementId);
    box.textContent = text;
    box.className = "form-message " + type;
    box.style.display = "block";

    clearTimeout(messageTimers[elementId]);
    messageTimers[elementId] = setTimeout(() => {
        box.style.display = "none";
    }, 4500);
}

function showMessage(text, type) {
    showBoxMessage("formMessage", text, type);
}

function showAuthMessage(text, type) {
    showBoxMessage("authMessage", text, type);
}

function switchAuthMode(mode) {
    authMode = mode;
    const isRegister = mode === "register";
    $("loginTabBtn").classList.toggle("active", !isRegister);
    $("registerTabBtn").classList.toggle("active", isRegister);
    $("authSubmitBtn").textContent = isRegister ? "Create Account" : "Sign In";
    $("passwordHint").style.display = isRegister ? "inline" : "none";
    $("authPassword").setAttribute("autocomplete", isRegister ? "new-password" : "current-password");
    $("authMessage").style.display = "none";
}

function showAuthView(messageText) {
    $("authSection").style.display = "block";
    $("dashboardSection").style.display = "none";
    $("headerUser").style.display = "none";
    $("studentTableBody").innerHTML = "";
    if (messageText) {
        showAuthMessage(messageText, "error");
    }
}

function showDashboardView(user) {
    $("authSection").style.display = "none";
    $("dashboardSection").style.display = "grid";
    $("headerUser").style.display = "flex";
    $("userBadge").textContent = "👤 " + (user && user.username ? user.username : "Signed in");
}

function logout(expiredMessage) {
    clearSession();
    $("authPassword").value = "";
    showAuthView(expiredMessage || "");
}

async function authFetch(url, options = {}) {
    const token = getToken();
    const headers = Object.assign({}, options.headers || {});
    if (token) {
        headers["Authorization"] = "Bearer " + token;
    }
    const response = await fetch(url, Object.assign({}, options, { headers }));
    if (response.status === 401) {
        logout("Your session has expired. Please sign in again.");
        throw new Error("UNAUTHORIZED");
    }
    return response;
}

async function submitAuth() {
    const username = $("authUsername").value.trim();
    const password = $("authPassword").value;

    if (!username || !password) {
        showAuthMessage("Please enter both username and password.", "error");
        return;
    }
    if (authMode === "register" && password.length < 6) {
        showAuthMessage("Password must be at least 6 characters.", "error");
        return;
    }

    const btn = $("authSubmitBtn");
    const defaultLabel = authMode === "register" ? "Create Account" : "Sign In";
    btn.disabled = true;
    btn.textContent = authMode === "register" ? "Creating account…" : "Signing in…";

    try {
        const endpoint = authMode === "register" ? "/register" : "/login";
        const response = await fetch(AUTH_URL + endpoint, {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ username, password })
        });
        const data = await response.json();

        if (!response.ok) {
            showAuthMessage(data.error || "Authentication failed.", "error");
            return;
        }

        setSession(data.token, data.user);
        $("authPassword").value = "";
        showDashboardView(data.user);
        await loadStudents();
    } catch (error) {
        showAuthMessage("Could not reach the backend server.", "error");
        console.error("Auth error:", error);
    } finally {
        btn.disabled = false;
        btn.textContent = defaultLabel;
    }
}

function calculateGrade(percentage) {
    if (percentage >= 90) return "A+";
    if (percentage >= 80) return "A";
    if (percentage >= 70) return "B";
    if (percentage >= 60) return "C";
    if (percentage >= 50) return "D";
    return "F";
}

function gradeBadgeHTML(grade) {
    const safeGrade = escapeHtml(grade);
    const cssClass = grade === "A+" ? "grade-Aplus" : "grade-" + safeGrade;
    return `<span class="grade-badge ${cssClass}">${safeGrade}</span>`;
}

function clearForm() {
    $("studentName").value = "";
    $("studentMarks").value = "";
    $("previewBadge").textContent = "—";
    $("previewBadge").className = "preview-badge";
}

function validateStudentInput(name, marksRaw) {
    if (!name) {
        return "Please enter the student's name.";
    }
    if (name.length > 100) {
        return "Student name must be 100 characters or fewer.";
    }
    const marks = Number(marksRaw);
    if (marksRaw === "" || !Number.isFinite(marks)) {
        return "Please enter a valid marks value.";
    }
    if (marks < 0 || marks > 100) {
        return "Marks must be between 0 and 100.";
    }
    return null;
}

$("studentMarks").addEventListener("input", function () {
    const marks = parseFloat(this.value);
    const badge = $("previewBadge");

    if (this.value === "" || !Number.isFinite(marks) || marks < 0 || marks > 100) {
        badge.textContent = "—";
        badge.className = "preview-badge";
        return;
    }

    const grade = calculateGrade(marks);
    const cssClass = grade === "A+" ? "grade-Aplus" : "grade-" + grade;
    badge.textContent = grade;
    badge.className = "preview-badge grade-badge " + cssClass;
});

function setTableState(icon, htmlContent, show) {
    const emptyState = $("emptyState");
    emptyState.innerHTML = `<span class="empty-icon">${icon}</span><p>${htmlContent}</p>`;
    emptyState.style.display = show ? "block" : "none";
}

async function loadStudents() {
    const tbody = $("studentTableBody");
    if (cachedStudents.length === 0) {
        tbody.innerHTML = "";
        setTableState("⏳", "Loading student records…<br><small>If the server just woke up, this may take a few seconds.</small>", true);
    }

    try {
        const response = await authFetch(STUDENTS_URL);
        const data = await response.json();
        if (!response.ok) {
            throw new Error(data.error || "Failed to load students.");
        }
        cachedStudents = Array.isArray(data) ? data : [];
        renderTable(cachedStudents);
    } catch (error) {
        if (error.message === "UNAUTHORIZED") return;
        console.error("Failed to load students:", error);
        tbody.innerHTML = "";
        setTableState(
            "⚠️",
            `Could not load student records.<br><button class="btn btn-retry" onclick="loadStudents()">Retry</button>`,
            true
        );
    }
}

function renderTable(students) {
    const tbody = $("studentTableBody");
    const recordCount = $("recordCount");

    recordCount.textContent = students.length + (students.length === 1 ? " student" : " students");

    if (students.length === 0) {
        tbody.innerHTML = "";
        setTableState("📭", "No student records yet.<br>Add one using the form.", true);
        return;
    }

    setTableState("", "", false);

    tbody.innerHTML = students.map((student, index) => `
        <tr id="row-${student.id}">
            <td>${index + 1}</td>
            <td data-field="name">${escapeHtml(student.name)}</td>
            <td data-field="marks">${Number(student.marks)}</td>
            <td>${Number(student.percentage).toFixed(2)}%</td>
            <td>${gradeBadgeHTML(student.grade)}</td>
            <td>
                <div class="action-group">
                    <button class="btn btn-edit" onclick="startEdit(${student.id})">✏️ Edit</button>
                    <button class="btn btn-delete" onclick="deleteStudent(${student.id})">🗑️ Delete</button>
                </div>
            </td>
        </tr>`).join("");
}

async function addStudent() {
    const name = $("studentName").value.trim();
    const marksRaw = $("studentMarks").value.trim();

    const validationError = validateStudentInput(name, marksRaw);
    if (validationError) {
        showMessage(validationError, "error");
        $(!name ? "studentName" : "studentMarks").focus();
        return;
    }

    const addBtn = $("addBtn");
    addBtn.disabled = true;
    addBtn.textContent = "Saving…";

    try {
        const response = await authFetch(STUDENTS_URL, {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ name, marks: Number(marksRaw) })
        });

        const result = await response.json();

        if (response.ok) {
            showMessage("✅ Student added successfully!", "success");
            clearForm();
            await loadStudents();
        } else {
            showMessage("❌ Error: " + (result.error || "Something went wrong."), "error");
        }
    } catch (error) {
        if (error.message === "UNAUTHORIZED") return;
        showMessage("❌ Could not reach the backend server.", "error");
        console.error("Add student error:", error);
    } finally {
        addBtn.disabled = false;
        addBtn.textContent = "Add Student";
    }
}

async function deleteStudent(id) {
    if (!window.confirm("Delete this student? This cannot be undone.")) {
        return;
    }

    try {
        const response = await authFetch(STUDENTS_URL + "?id=" + encodeURIComponent(id), {
            method: "DELETE"
        });
        const result = await response.json();

        if (response.ok) {
            showMessage("🗑️ Student deleted.", "success");
            await loadStudents();
        } else {
            showMessage("❌ Error: " + (result.error || "Could not delete."), "error");
        }
    } catch (error) {
        if (error.message === "UNAUTHORIZED") return;
        showMessage("❌ Could not reach the backend server.", "error");
        console.error("Delete error:", error);
    }
}

function startEdit(id) {
    const student = cachedStudents.find((s) => s.id === id);
    const row = $("row-" + id);
    if (!student || !row) return;

    row.querySelector("[data-field='name']").innerHTML =
        `<input type="text" id="edit-name-${id}" class="inline-input" maxlength="100" value="${escapeHtml(student.name)}" />`;

    row.querySelector("[data-field='marks']").innerHTML =
        `<input type="number" id="edit-marks-${id}" class="inline-input inline-input--marks" value="${Number(student.marks)}" min="0" max="100" step="0.01" />`;

    const actionCell = row.cells[row.cells.length - 1];
    actionCell.innerHTML = `
        <div class="action-group">
            <button class="btn btn-save" id="save-btn-${id}" onclick="saveEdit(${id})">💾 Save</button>
            <button class="btn btn-delete" onclick="cancelEdit()">✕ Cancel</button>
        </div>`;

    $("edit-name-" + id).focus();
}

async function saveEdit(id) {
    const name = $("edit-name-" + id).value.trim();
    const marksRaw = $("edit-marks-" + id).value.trim();

    const validationError = validateStudentInput(name, marksRaw);
    if (validationError) {
        showMessage(validationError, "error");
        return;
    }

    const saveBtn = $("save-btn-" + id);
    if (saveBtn) {
        saveBtn.disabled = true;
        saveBtn.textContent = "Saving…";
    }

    try {
        const response = await authFetch(STUDENTS_URL, {
            method: "PUT",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ id, name, marks: Number(marksRaw) })
        });
        const result = await response.json();

        if (response.ok) {
            showMessage("✅ Student updated successfully!", "success");
            await loadStudents();
        } else {
            showMessage("❌ Error: " + (result.error || "Could not update."), "error");
            if (saveBtn) {
                saveBtn.disabled = false;
                saveBtn.textContent = "💾 Save";
            }
        }
    } catch (error) {
        if (error.message === "UNAUTHORIZED") return;
        showMessage("❌ Could not reach the backend server.", "error");
        console.error("Update error:", error);
        if (saveBtn) {
            saveBtn.disabled = false;
            saveBtn.textContent = "💾 Save";
        }
    }
}

function cancelEdit() {
    renderTable(cachedStudents);
}

$("authUsername").addEventListener("keydown", function (e) {
    if (e.key === "Enter") $("authPassword").focus();
});

$("authPassword").addEventListener("keydown", function (e) {
    if (e.key === "Enter") submitAuth();
});

$("studentName").addEventListener("keydown", function (e) {
    if (e.key === "Enter") $("studentMarks").focus();
});

$("studentMarks").addEventListener("keydown", function (e) {
    if (e.key === "Enter") addStudent();
});

(function init() {
    if (getToken()) {
        showDashboardView(getStoredUser());
        loadStudents();
    } else {
        showAuthView();
    }
})();
