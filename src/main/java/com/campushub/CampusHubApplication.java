package com.campushub;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicLong;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

@SpringBootApplication
@RestController
@RequestMapping("/api")
public class CampusHubApplication {

    public static void main(String[] args) {
        SpringApplication.run(CampusHubApplication.class, args);
    }

    private static final List<String> DEPARTMENTS =
            List.of("CSE", "CSE AIML", "AI & DS", "ISC", "EC", "EEE");

    private static final List<String> STATUSES = List.of(
            "Submitted", "Under Verification", "Processing",
            "Awaiting Approval", "Delayed", "Need Documents",
            "Ready for Collection", "Collected", "Rejected");

    @Value("${campushub.office.username:officer}")
    private String officeUsername;

    @Value("${campushub.office.password:Office@123}")
    private String officePassword;

    @Value("${campushub.admin.username:admin}")
    private String adminUsername;

    @Value("${campushub.admin.password:Admin@123}")
    private String adminPassword;

    private final AtomicLong nextId = new AtomicLong(1001);
    private final Map<String, Map<String, Object>> students = new LinkedHashMap<>();
    private final List<Map<String, Object>> requests = new ArrayList<>();
    private final SecureRandom secureRandom = new SecureRandom();

    private ResponseEntity<?> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(result(message, null));
    }

    private Map<String, Object> result(String message, Object data) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("message", message);
        map.put("data", data);
        return map;
    }

    private String role(HttpSession session) {
        return (String) session.getAttribute("role");
    }

    private String username(HttpSession session) {
        return (String) session.getAttribute("username");
    }

    private boolean loggedIn(HttpSession session) {
        return role(session) != null;
    }

    private boolean isDepartment(String department) {
        return DEPARTMENTS.contains(department);
    }

    private String hashPassword(String password, byte[] salt) {
        try {
            PBEKeySpec spec = new PBEKeySpec(
                    password.toCharArray(), salt, 120000, 256);

            byte[] hash = SecretKeyFactory
                    .getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec)
                    .getEncoded();

            spec.clearPassword();

            return Base64.getEncoder().encodeToString(hash);

        } catch (Exception e) {
            throw new IllegalStateException(
                    "Could not secure password.", e);
        }
    }

    private Map<String, String> passwordRecord(String password) {
        byte[] salt = new byte[16];
        secureRandom.nextBytes(salt);

        Map<String, String> record = new LinkedHashMap<>();

        record.put("salt",
                Base64.getEncoder().encodeToString(salt));

        record.put("hash", hashPassword(password, salt));

        return record;
    }

    private boolean passwordMatches(
            String password, Map<String, Object> student) {

        try {
            @SuppressWarnings("unchecked")
            Map<String, String> record =
                    (Map<String, String>) student.get("passwordRecord");

            byte[] salt =
                    Base64.getDecoder().decode(record.get("salt"));

            byte[] expected =
                    Base64.getDecoder().decode(record.get("hash"));

            byte[] actual =
                    Base64.getDecoder().decode(
                            hashPassword(password, salt));

            return MessageDigest.isEqual(expected, actual);

        } catch (Exception e) {
            return false;
        }
    }

    private Map<String, Object> publicStudent(
            Map<String, Object> student) {

        Map<String, Object> safe = new LinkedHashMap<>();

        safe.put("studentName", student.get("studentName"));
        safe.put("usn", student.get("usn"));
        safe.put("department", student.get("department"));
        safe.put("username", student.get("username"));
        safe.put("createdAt", student.get("createdAt"));

        return safe;
    }

    private Map<String, Object> historyEntry(
            String status, String note, String actor) {

        Map<String, Object> h = new LinkedHashMap<>();

        h.put("status", status);
        h.put("note", note);
        h.put("actor", actor);
        h.put("time", LocalDateTime.now().toString());

        return h;
    }

    // STUDENT REGISTRATION

    @PostMapping("/register")
    public synchronized ResponseEntity<?> register(
            @RequestBody Map<String, String> body) {

        String name = body.getOrDefault("studentName", "").trim();
        String usn = body.getOrDefault("usn", "").trim().toUpperCase();
        String department = body.getOrDefault("department", "").trim();
        String user = body.getOrDefault("username", "").trim();
        String password = body.getOrDefault("password", "");

        if (name.isBlank() || usn.isBlank()
                || department.isBlank() || user.isBlank()
                || password.isBlank()) {

            return error(HttpStatus.BAD_REQUEST,
                    "Please complete every registration field.");
        }

        if (!isDepartment(department)) {
            return error(HttpStatus.BAD_REQUEST,
                    "Select a valid department.");
        }

        if (user.length() < 4 || password.length() < 8) {
            return error(HttpStatus.BAD_REQUEST,
                    "Username must have at least 4 characters and password at least 8 characters.");
        }

        if (students.containsKey(user.toLowerCase())) {
            return error(HttpStatus.CONFLICT,
                    "That username is already registered.");
        }

        boolean usnExists = students.values().stream()
                .anyMatch(s -> usn.equalsIgnoreCase(
                        String.valueOf(s.get("usn"))));

        if (usnExists) {
            return error(HttpStatus.CONFLICT,
                    "An account with that USN already exists.");
        }

        Map<String, Object> student = new LinkedHashMap<>();

        student.put("studentName", name);
        student.put("usn", usn);
        student.put("department", department);
        student.put("username", user);
        student.put("passwordRecord", passwordRecord(password));
        student.put("createdAt", LocalDateTime.now().toString());

        students.put(user.toLowerCase(), student);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(result(
                        "Registration successful. You can now log in.",
                        publicStudent(student)));
    }

    // LOGIN

    @PostMapping("/login")
    public ResponseEntity<?> login(
            @RequestBody Map<String, String> body,
            HttpServletRequest request) {

        String selectedRole =
                body.getOrDefault("role", "").trim().toUpperCase();

        String user =
                body.getOrDefault("username", "").trim();

        String password =
                body.getOrDefault("password", "");

        Map<String, Object> student =
                students.get(user.toLowerCase());

        boolean valid = false;

        if ("STUDENT".equals(selectedRole) && student != null) {
            valid = passwordMatches(password, student);

        } else if ("OFFICE".equals(selectedRole)) {
            valid = officeUsername.equals(user)
                    && officePassword.equals(password);

        } else if ("ADMIN".equals(selectedRole)) {
            valid = adminUsername.equals(user)
                    && adminPassword.equals(password);
        }

        if (!valid) {
            return error(HttpStatus.UNAUTHORIZED,
                    "Incorrect role, username, or password.");
        }

        HttpSession old = request.getSession(false);

        if (old != null) {
            old.invalidate();
        }

        HttpSession session = request.getSession(true);

        session.setAttribute("role", selectedRole);
        session.setAttribute("username", user);

        if ("STUDENT".equals(selectedRole)) {
            session.setAttribute(
                    "studentName", student.get("studentName"));

            session.setAttribute("usn", student.get("usn"));

            session.setAttribute(
                    "department", student.get("department"));
        }

        return ResponseEntity.ok(
                result("Login successful", sessionUser(session)));
    }

    private Map<String, Object> sessionUser(HttpSession session) {

        Map<String, Object> user = new LinkedHashMap<>();

        user.put("role", role(session));
        user.put("username", username(session));

        if ("STUDENT".equals(role(session))) {
            user.put("studentName",
                    session.getAttribute("studentName"));

            user.put("usn", session.getAttribute("usn"));

            user.put("department",
                    session.getAttribute("department"));
        }

        return user;
    }

    // CURRENT USER

    @GetMapping("/me")
    public ResponseEntity<?> me(HttpSession session) {

        if (!loggedIn(session)) {
            return error(HttpStatus.UNAUTHORIZED, "Please log in.");
        }

        return ResponseEntity.ok(
                result("Current user", sessionUser(session)));
    }

    // LOGOUT

    @PostMapping("/logout")
    public ResponseEntity<?> logout(HttpSession session) {

        session.invalidate();

        return ResponseEntity.ok(result("Logged out", null));
    }

    // DEPARTMENTS

    @GetMapping("/departments")
    public ResponseEntity<?> departments() {

        return ResponseEntity.ok(
                result("Departments", DEPARTMENTS));
    }

    // VIEW CERTIFICATE REQUESTS

    @GetMapping("/certificates")
    public synchronized ResponseEntity<?> getCertificates(
            @RequestParam(required = false) String department,
            HttpSession session) {

        if (!loggedIn(session)) {
            return error(HttpStatus.UNAUTHORIZED, "Please log in.");
        }

        List<Map<String, Object>> visible = new ArrayList<>();

        for (Map<String, Object> r : requests) {

            if ("STUDENT".equals(role(session))) {

                if (username(session).equals(r.get("student"))) {
                    visible.add(r);
                }

            } else if ("OFFICE".equals(role(session))) {

                if (department == null || department.isBlank()
                        || department.equals(r.get("department"))) {

                    visible.add(r);
                }

            } else if ("ADMIN".equals(role(session))) {

                visible.add(r);
            }
        }

        if ("OFFICE".equals(role(session))
                && department != null
                && !department.isBlank()
                && !isDepartment(department)) {

            return error(HttpStatus.BAD_REQUEST,
                    "Invalid department filter.");
        }

        return ResponseEntity.ok(
                result("Certificate requests", visible));
    }

    // SUBMIT CERTIFICATE REQUEST

    @PostMapping("/certificates")
    public synchronized ResponseEntity<?> createCertificate(
            @RequestBody Map<String, String> body,
            HttpSession session) {

        if (!"STUDENT".equals(role(session))) {
            return error(HttpStatus.FORBIDDEN,
                    "Only students can submit requests.");
        }

        String type =
                body.getOrDefault("certificateType", "").trim();

        String purpose =
                body.getOrDefault("purpose", "").trim();

        if (type.isBlank() || purpose.isBlank()) {
            return error(HttpStatus.BAD_REQUEST,
                    "Enter certificate type and purpose.");
        }

        LocalDate expected;

        try {
            String date =
                    body.getOrDefault("expectedDate", "").trim();

            expected = date.isBlank()
                    ? LocalDate.now().plusDays(5)
                    : LocalDate.parse(date);

        } catch (Exception e) {
            return error(HttpStatus.BAD_REQUEST,
                    "Enter a valid expected date.");
        }

        Map<String, Object> r = new LinkedHashMap<>();

        r.put("id", nextId.getAndIncrement());
        r.put("student", username(session));
        r.put("studentName", session.getAttribute("studentName"));
        r.put("usn", session.getAttribute("usn"));
        r.put("department", session.getAttribute("department"));
        r.put("certificateType", type);
        r.put("purpose", purpose);
        r.put("status", "Submitted");
        r.put("submittedAt", LocalDateTime.now().toString());
        r.put("originalExpectedDate", expected.toString());
        r.put("expectedDate", expected.toString());
        r.put("delayReason", "");
        r.put("officeRemarks", "");
        r.put("updatedAt", LocalDateTime.now().toString());
        r.put("updatedBy", username(session));

        List<Map<String, Object>> history = new ArrayList<>();

        history.add(historyEntry(
                "Submitted", "Request submitted", username(session)));

        r.put("history", history);

        requests.add(r);

        return ResponseEntity.ok(
                result("Certificate request submitted", r));
    }

    // OFFICE / ADMIN UPDATE REQUEST

    @PatchMapping("/certificates/{id}")
    public synchronized ResponseEntity<?> updateCertificate(
            @PathVariable long id,
            @RequestBody Map<String, String> body,
            HttpSession session) {

        if (!"OFFICE".equals(role(session))
                && !"ADMIN".equals(role(session))) {

            return error(HttpStatus.FORBIDDEN,
                    "Office or administrator access required.");
        }

        String newStatus = body.get("status");

        if (newStatus != null
                && !STATUSES.contains(newStatus.trim())) {

            return error(HttpStatus.BAD_REQUEST,
                    "Invalid certificate status.");
        }

        LocalDate parsedDate = null;

        String newDate = body.get("expectedDate");

        if (newDate != null && !newDate.isBlank()) {
            try {
                parsedDate = LocalDate.parse(newDate.trim());

            } catch (Exception e) {
                return error(HttpStatus.BAD_REQUEST,
                        "Enter a valid expected date.");
            }
        }

        for (Map<String, Object> r : requests) {

            if (((Number) r.get("id")).longValue() != id) {
                continue;
            }

            String oldStatus = String.valueOf(r.get("status"));
            String oldDate = String.valueOf(r.get("expectedDate"));

            List<String> changes = new ArrayList<>();

            if (newStatus != null
                    && !newStatus.trim().equals(oldStatus)) {

                r.put("status", newStatus.trim());

                changes.add("Status changed to " + newStatus.trim());
            }

            if (parsedDate != null
                    && !parsedDate.toString().equals(oldDate)) {

                r.put("expectedDate", parsedDate.toString());

                changes.add("Expected date revised to " + parsedDate);
            }

            for (String field :
                    List.of("delayReason", "officeRemarks")) {

                if (body.containsKey(field)) {

                    String value = body.get(field) == null
                            ? ""
                            : body.get(field).trim();

                    String old = String.valueOf(
                            r.getOrDefault(field, ""));

                    if (!value.equals(old)) {

                        r.put(field, value);

                        changes.add(field.equals("delayReason")
                                ? (value.isBlank()
                                    ? "Delay reason cleared"
                                    : "Delay reason updated")
                                : (value.isBlank()
                                    ? "Office remarks cleared"
                                    : "Office remarks updated"));
                    }
                }
            }

            r.put("updatedAt", LocalDateTime.now().toString());
            r.put("updatedBy", username(session));

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> history =
                    (List<Map<String, Object>>) r.get("history");

            history.add(historyEntry(
                    String.valueOf(r.get("status")),
                    changes.isEmpty()
                            ? "Request details saved"
                            : String.join("; ", changes),
                    username(session)));

            return ResponseEntity.ok(
                    result("Certificate request updated", r));
        }

        return error(HttpStatus.NOT_FOUND,
                "Certificate request not found.");
    }

    // ADMIN: VIEW ALL STUDENTS

    @GetMapping("/admin/students")
    public synchronized ResponseEntity<?> getStudents(
            HttpSession session) {

        if (!"ADMIN".equals(role(session))) {
            return error(HttpStatus.FORBIDDEN,
                    "Administrator access required.");
        }

        List<Map<String, Object>> safe = students.values()
                .stream()
                .map(this::publicStudent)
                .toList();

        return ResponseEntity.ok(
                result("Registered students", safe));
    }

    // ADMIN DASHBOARD SUMMARY

    @GetMapping("/admin/summary")
    public synchronized ResponseEntity<?> adminSummary(
            HttpSession session) {

        if (!"ADMIN".equals(role(session))) {
            return error(HttpStatus.FORBIDDEN,
                    "Administrator access required.");
        }

        Map<String, Object> stats = new LinkedHashMap<>();

        stats.put("total", requests.size());

        for (String status : STATUSES) {
            stats.put(status,
                    requests.stream()
                            .filter(r -> status.equals(r.get("status")))
                            .count());
        }

        stats.put("overdue", requests.stream().filter(r -> {

            String status = String.valueOf(r.get("status"));
            String date = String.valueOf(r.get("expectedDate"));

            return !Set.of("Collected", "Rejected").contains(status)
                    && LocalDate.parse(date).isBefore(LocalDate.now());

        }).count());

        Map<String, Long> byType = new TreeMap<>();

        Map<String, Long> byDepartment = new LinkedHashMap<>();

        for (String dept : DEPARTMENTS) {
            byDepartment.put(dept, 0L);
        }

        for (Map<String, Object> r : requests) {

            String type = String.valueOf(r.get("certificateType"));

            byType.put(type,
                    byType.getOrDefault(type, 0L) + 1);

            String dept = String.valueOf(r.get("department"));

            byDepartment.put(dept,
                    byDepartment.getOrDefault(dept, 0L) + 1);
        }

        stats.put("byCertificateType", byType);
        stats.put("byDepartment", byDepartment);
        stats.put("registeredStudents", students.size());

        return ResponseEntity.ok(
                result("Admin dashboard summary", stats));
    }
}