
let selectedRole = "";
let currentUser = null;
let currentFilter = "ALL";

const $ = id => document.getElementById(id);

async function api(url, options = {}) {
    const response = await fetch(url, {
        ...options,
        credentials: "same-origin",
        headers: {
            "Content-Type": "application/json",
            ...(options.headers || {})
        }
    });

    const result = await response.json().catch(() => ({}));

    if (!response.ok) {
        throw new Error(result.message || "Something went wrong.");
    }

    return result.data;
}

function showNotice(message) {
    $("notice").textContent = message;
}

function chooseRole(role) {
    selectedRole = role;

    const titles = {
        STUDENT: "Student Login",
        OFFICE: "Office Login",
        ADMIN: "Administrator Login"
    };

    $("loginTitle").textContent = titles[role];
    $("loginError").textContent = "";
    $("loginForm").reset();

    $("rolePage").classList.add("hidden");
    $("dashboard").classList.add("hidden");
    $("loginPage").classList.remove("hidden");
    showNotice("");
    $("username").focus();
}

function showRoles() {
    $("loginPage").classList.add("hidden");
    $("dashboard").classList.add("hidden");
    $("rolePage").classList.remove("hidden");
    showNotice("");
}

$("showPassword").addEventListener("change", event => {
    $("password").type = event.target.checked
        ? "text" : "password";
});

$("loginForm").addEventListener("submit", async event => {
    event.preventDefault();
    $("loginError").textContent = "";

    const button = $("loginForm").querySelector("button[type=submit]");
    button.disabled = true;
    button.textContent = "Checking...";

    try {
        currentUser = await api("/api/login", {
            method: "POST",
            body: JSON.stringify({
                role: selectedRole,
                username: $("username").value.trim(),
                password: $("password").value
            })
        });

        await openDashboard();
    } catch (error) {
        $("loginError").textContent = error.message;
    } finally {
        button.disabled = false;
        button.textContent = "Login Securely →";
    }
});

async function openDashboard() {
    $("rolePage").classList.add("hidden");
    $("loginPage").classList.add("hidden");
    $("dashboard").classList.remove("hidden");

    const titles = {
        STUDENT: "Student Dashboard",
        OFFICE: "Office Dashboard",
        ADMIN: "Administrator Dashboard"
    };

    $("dashboardTitle").textContent = titles[currentUser.role];
    $("welcomeText").textContent =
        "Welcome, " + currentUser.username + ".";

    renderActions();
    await loadRequests();
}

function renderActions() {
    const actions = {
        STUDENT: [
            ["➕", "New Request", "Report a campus issue",
                () => {
                    $("requestFormPanel").classList.remove("hidden");
                    $("location").focus();
                }],
            ["📋", "My Requests", "Track your submissions",
                () => loadRequests("ALL")],
            ["🔄", "Refresh Status", "Get the latest updates",
                () => loadRequests("ALL")]
        ],
        OFFICE: [
            ["📥", "All Requests", "Review all submissions",
                () => loadRequests("ALL")],
            ["⏳", "Pending", "Requests awaiting a decision",
                () => loadRequests("Pending")],
            ["✅", "Approved", "Accepted requests",
                () => loadRequests("Approved")],
            ["❌", "Rejected", "Declined requests",
                () => loadRequests("Rejected")],
            ["🏁", "Completed", "Finished work",
                () => loadRequests("Completed")],
            ["🔄", "Refresh", "Update the request list",
                () => loadRequests()]
        ],
        ADMIN: [
            ["📋", "All Requests", "Monitor every request",
                () => loadRequests("ALL")],
            ["⏳", "Pending", "Review pending requests",
                () => loadRequests("Pending")],
            ["📊", "Approved", "Review approved work",
                () => loadRequests("Approved")],
            ["🏁", "Completed", "View completed work",
                () => loadRequests("Completed")],
            ["🔄", "Refresh", "Update dashboard data",
                () => loadRequests()]
        ]
    };

    $("quickActions").replaceChildren();

    actions[currentUser.role].forEach(([icon, title, subtitle, action]) => {
        const button = document.createElement("button");
        button.className = "action-card";

        const heading = document.createElement("strong");
        heading.textContent = icon + " " + title;

        const detail = document.createElement("span");
        detail.textContent = subtitle;

        button.append(heading, detail);
        button.addEventListener("click", action);
        $("quickActions").append(button);
    });

    $("requestFormPanel").classList.toggle(
        "hidden", currentUser.role !== "STUDENT"
    );

    $("requestHeading").textContent =
        currentUser.role === "STUDENT"
            ? "My Requests" : "Maintenance Requests";
}

async function loadRequests(filter = currentFilter) {
    currentFilter = filter;

    try {
        const requests = await api("/api/requests");
        renderRequests(requests);
        showNotice(requests.length + " request(s) found.");
    } catch (error) {
        showNotice(error.message);
    }
}

function renderRequests(requests) {
    $("requestList").replaceChildren();

    const visible = currentFilter === "ALL"
        ? requests
        : requests.filter(r => r.status === currentFilter);

    if (visible.length === 0) {
        const empty = document.createElement("p");
        empty.className = "muted";
        empty.textContent = "No requests in this category.";
        $("requestList").append(empty);
        return;
    }

    visible.forEach(request => {
        const card = document.createElement("article");
        card.className = "request-card";

        const top = document.createElement("div");
        top.className = "request-top";

        const title = document.createElement("strong");
        title.textContent = "Request #" + request.id + " · "
            + request.location;

        const status = document.createElement("span");
        status.className = "status status-"
            + request.status.toLowerCase();
        status.textContent = request.status;

        top.append(title, status);

        const student = document.createElement("p");
        student.textContent = "Submitted by: " + request.student;

        const description = document.createElement("p");
        description.textContent = request.description;

        const date = document.createElement("small");
        date.className = "muted";
        date.textContent = "Created: " + request.createdAt;

        card.append(top, student, description, date);

        if (currentUser.role !== "STUDENT") {
            const actions = document.createElement("div");
            actions.className = "request-actions";

            const choices = currentUser.role === "OFFICE"
                ? [
                    ["Approve", "Approved"],
                    ["Reject", "Rejected"],
                    ["Mark Completed", "Completed"]
                ]
                : [
                    ["Approve", "Approved"],
                    ["Reject", "Rejected"],
                    ["Mark Pending", "Pending"],
                    ["Mark Completed", "Completed"]
                ];

            choices.forEach(([label, value]) => {
                const button = document.createElement("button");
                button.textContent = label;
                button.addEventListener("click", () =>
                    updateStatus(request.id, value)
                );
                actions.append(button);
            });

            card.append(actions);
        }

        $("requestList").append(card);
    });
}

async function updateStatus(id, status) {
    try {
        await api("/api/requests/" + id, {
            method: "PATCH",
            body: JSON.stringify({ status })
        });

        showNotice("Request #" + id + " updated to " + status + ".");
        await loadRequests();
    } catch (error) {
        showNotice(error.message);
    }
}

$("requestForm").addEventListener("submit", async event => {
    event.preventDefault();

    try {
        await api("/api/requests", {
            method: "POST",
            body: JSON.stringify({
                location: $("location").value.trim(),
                description: $("description").value.trim()
            })
        });

        $("requestForm").reset();
        $("requestFormPanel").classList.add("hidden");
        currentFilter = "ALL";
        showNotice("Request submitted successfully.");
        await loadRequests("ALL");
    } catch (error) {
        showNotice(error.message);
    }
});

async function logout() {
    try {
        await api("/api/logout", { method: "POST" });
    } catch (_) {
        // Return to the login screen even if the session expired.
    }

    currentUser = null;
    selectedRole = "";
    currentFilter = "ALL";
    $("dashboard").classList.add("hidden");
    $("loginPage").classList.add("hidden");
    $("rolePage").classList.remove("hidden");
    $("requestList").replaceChildren();
    showNotice("You have been logged out.");
}

// Restore an existing session when the page is refreshed.
(async function restoreSession() {
    try {
        currentUser = await api("/api/me");
        await openDashboard();
    } catch (_) {
        showRoles();
    }
})();
