import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.awt.Desktop;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.Executors;

public class backend {

    static final int PORT = 8080;

    static final List<String> DEPARTMENTS = Arrays.asList(
        "CSE", "CSE AIML", "AI & DS", "ISC", "EC", "EEE"
    );

    static final List<String> STATUSES = Arrays.asList(
        "Submitted", "Under Verification", "Processing",
        "Awaiting Approval", "Delayed", "Need Documents",
        "Ready for Collection", "Ready for Download", "Collected", "Rejected"
    );

    static final Map<String, Student> students = new LinkedHashMap<>();
    static final List<CertificateRequest> requests = new ArrayList<>();
    static final Map<String, UserSession> sessions = new HashMap<>();

    static int nextId = 1001;

    // Keep all saved data beside the compiled backend.class file.
    // This prevents data from being split across folders when the program
    // is launched from a different terminal working directory.
    static final Path APP_FOLDER = getApplicationFolder();
    static final Path DATA_FOLDER = APP_FOLDER.resolve("data");
    static final Path UPLOAD_FOLDER = DATA_FOLDER.resolve("uploads");
    static final Path DATA_FILE = DATA_FOLDER.resolve("smartcampus_data.dat");
    static final Path EXCEL_FILE = DATA_FOLDER.resolve("SmartCampusHub_Records.xls");

    static Path getApplicationFolder() {
        try {
            return Paths.get(
                backend.class.getProtectionDomain()
                    .getCodeSource().getLocation().toURI()
            ).toAbsolutePath().normalize();
        } catch (Exception e) {
            return Paths.get(System.getProperty("user.dir"))
                .toAbsolutePath().normalize();
        }
    }

    static class Store implements Serializable {
        private static final long serialVersionUID = 1L;

        Map<String, Student> students;
        List<CertificateRequest> requests;
        int nextId;

        Store(Map<String, Student> students,
              List<CertificateRequest> requests,
              int nextId) {
            this.students = students;
            this.requests = requests;
            this.nextId = nextId;
        }
    }

    static class Student implements Serializable {
        private static final long serialVersionUID = 1L;

        String name, usn, department, username, password, createdAt;

        Student(String name, String usn, String department,
                String username, String password) {
            this.name = name;
            this.usn = usn;
            this.department = department;
            this.username = username;
            this.password = password;
            this.createdAt = LocalDateTime.now().toString();
        }
    }

    static class UserSession {
        String role;
        String username;

        UserSession(String role, String username) {
            this.role = role;
            this.username = username;
        }
    }

    static class CertificateRequest implements Serializable {
        private static final long serialVersionUID = 1L;

        int id;

        String student, studentName, usn, department;
        String certificateType, purpose, status;
        String submittedAt, originalExpectedDate, expectedDate;
        String officeRemarks, updatedAt, updatedBy;
        String fileName, documentName;
        String documentFormat, hardCopyStatus, digitalOption;
        String signedFileName = "";

        boolean softCopy;

        List<String> requiredDocs = new ArrayList<>();

        CertificateRequest(int id, Student s,
                           Map<String, String> data,
                           String fileName) {

            this.id = id;
            student = s.username;
            studentName = s.name;
            usn = s.usn;
            department = s.department;

            certificateType = data.getOrDefault("certificateType", "");
            purpose = data.getOrDefault("purpose", "");

            status = "Submitted";
            submittedAt = LocalDateTime.now().toString();

            expectedDate = data.getOrDefault(
                "expectedDate",
                LocalDate.now().plusDays(5).toString()
            );

            originalExpectedDate = expectedDate;

            officeRemarks = "";
            updatedAt = submittedAt;
            updatedBy = s.username;

            documentFormat = data.getOrDefault(
                "documentFormat", "Hardcopy"
            );

            hardCopyStatus = data.getOrDefault(
                "hardCopyStatus", "Not Submitted"
            );

            digitalOption = data.getOrDefault("digitalOption", "");

            softCopy = "Soft Copy"
                .equalsIgnoreCase(documentFormat);

            this.fileName = fileName;
            documentName = data.getOrDefault("documentName", "");
        }
    }

    static class UploadData {
        Map<String, String> fields = new HashMap<>();
        String originalFileName = "";
        byte[] fileBytes = new byte[0];
    }

    public static void main(String[] args) throws Exception {

        Files.createDirectories(DATA_FOLDER);
        Files.createDirectories(UPLOAD_FOLDER);

        loadData();

        HttpServer server = HttpServer.create(
            new InetSocketAddress(PORT), 0
        );

        server.createContext("/", backend::handle);
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();

        System.out.println("============================================");
        System.out.println("             SMART CAMPUS HUB");
        System.out.println("============================================");
        System.out.println("Server started: http://localhost:" + PORT);
        System.out.println("Office login: officer / Office@123");
        System.out.println("Admin login : admin / Admin@123");
        System.out.println("All generated files are stored inside data.");
        System.out.println("Press CTRL + C to stop the server.");

        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().browse(
                    new URI("http://localhost:" + PORT)
                );
            }
        } catch (Exception e) {
            System.out.println(
                "Open http://localhost:" + PORT + " in your browser."
            );
        }
    }

    static synchronized void saveData() throws IOException {

        Store data = new Store(students, requests, nextId);

        Path temp = DATA_FOLDER.resolve("smartcampus_data.tmp");

        try (ObjectOutputStream out =
                 new ObjectOutputStream(Files.newOutputStream(temp))) {
            out.writeObject(data);
        }

        try {
            Files.move(
                temp,
                DATA_FILE,
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            );
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(
                temp,
                DATA_FILE,
                StandardCopyOption.REPLACE_EXISTING
            );
        }

        exportExcel();
    }

    static synchronized void loadData() {

        if (!Files.exists(DATA_FILE)) {
            System.out.println("Starting with an empty database.");
            try {
                exportExcel();
            } catch (IOException e) {
                System.err.println("Could not create the initial Excel workbook: " + e.getMessage());
            }
            return;
        }

        try (ObjectInputStream in =
                 new ObjectInputStream(Files.newInputStream(DATA_FILE))) {

            Store data = (Store) in.readObject();

            students.clear();
            students.putAll(data.students);

            requests.clear();
            requests.addAll(data.requests);

            nextId = data.nextId;

            System.out.println(
                "Loaded " + students.size() + " students and "
                + requests.size() + " requests."
            );

            exportExcel();

        } catch (Exception e) {
            System.err.println(
                "Could not load saved data: " + e.getMessage()
            );
            System.err.println(
                "Existing data was not overwritten."
            );
        }
    }

    static void handle(HttpExchange x) throws IOException {

        String path = x.getRequestURI().getPath();
        String method = x.getRequestMethod();

        try {

            if (path.equals("/") && method.equals("GET")) {
                serveFrontend(x);
                return;
            }

            if (path.startsWith("/files/") && method.equals("GET")) {
                serveFile(x, path.substring(7));
                return;
            }

            if (path.equals("/api/register") && method.equals("POST")) {
                register(x);
                return;
            }

            if (path.equals("/api/login") && method.equals("POST")) {
                login(x);
                return;
            }

            if (path.equals("/api/me") && method.equals("GET")) {
                me(x);
                return;
            }

            if (path.equals("/api/logout") && method.equals("POST")) {
                logout(x);
                return;
            }

            if (path.equals("/api/certificates") && method.equals("GET")) {
                listCertificates(x);
                return;
            }

            if (path.equals("/api/certificates") && method.equals("POST")) {
                createCertificate(x);
                return;
            }

            if (path.matches("/api/certificates/[0-9]+/signed-file")
                    && method.equals("POST")) {
                uploadSignedCertificate(x);
                return;
            }

            if (path.startsWith("/api/certificates/")
                    && method.equals("POST")) {
                updateCertificate(x);
                return;
            }

            if (path.startsWith("/api/certificates/")
                    && method.equals("DELETE")) {
                cancelCertificate(x);
                return;
            }

            if (path.equals("/api/reset-password")
                    && method.equals("POST")) {
                resetPassword(x);
                return;
            }

            if (path.equals("/api/admin/students")
                    && method.equals("GET")) {
                adminStudents(x);
                return;
            }

            if (path.equals("/api/admin/summary")
                    && method.equals("GET")) {
                adminSummary(x);
                return;
            }

            send(x, 404, object(
                "message", "Page or API not found.",
                "data", null
            ));

        } catch (Exception e) {

            send(x, 500, object(
                "message", "Server error: " + e.getMessage(),
                "data", null
            ));
        }
    }

    static void serveFrontend(HttpExchange x) throws IOException {

        Path file = APP_FOLDER.resolve("frontend.html");

        if (!Files.exists(file)) {
            sendText(
                x, 404,
                "frontend.html was not found beside backend.class. Keep both files in the same project folder."
            );
            return;
        }

        byte[] bytes = Files.readAllBytes(file);

        x.getResponseHeaders().set(
            "Content-Type", "text/html; charset=UTF-8"
        );

        x.sendResponseHeaders(200, bytes.length);

        try (OutputStream out = x.getResponseBody()) {
            out.write(bytes);
        }
    }

    static void serveFile(HttpExchange x, String name)
            throws IOException {

        String safe = Paths.get(name).getFileName().toString();
        Path file = UPLOAD_FOLDER.resolve(safe);

        if (!Files.exists(file)) {
            sendText(x, 404, "PDF not found.");
            return;
        }

        x.getResponseHeaders().set(
            "Content-Type", "application/pdf"
        );

        x.getResponseHeaders().set(
            "Content-Disposition",
            "inline; filename=\"" + safe.replace("\"", "") + "\""
        );

        byte[] bytes = Files.readAllBytes(file);

        x.sendResponseHeaders(200, bytes.length);

        try (OutputStream out = x.getResponseBody()) {
            out.write(bytes);
        }
    }

    static Map<String, String> readForm(HttpExchange x)
            throws IOException {

        String body = new String(
            x.getRequestBody().readAllBytes(),
            StandardCharsets.UTF_8
        );

        Map<String, String> result = new HashMap<>();

        for (String pair : body.split("&")) {

            if (pair.isEmpty()) continue;

            String[] p = pair.split("=", 2);

            String key = URLDecoder.decode(p[0], "UTF-8");

            String value = p.length > 1
                ? URLDecoder.decode(p[1], "UTF-8")
                : "";

            result.put(key, value);
        }

        return result;
    }

    static UploadData readMultipart(HttpExchange x)
            throws IOException {

        UploadData result = new UploadData();

        String type = x.getRequestHeaders().getFirst("Content-Type");

        if (type == null || !type.contains("boundary=")) {
            throw new IllegalArgumentException(
                "Upload form boundary is missing."
            );
        }

        String boundary = "--" +
            type.substring(type.indexOf("boundary=") + 9).trim();

        byte[] raw = x.getRequestBody().readAllBytes();

        /*
         * ISO-8859-1 preserves every byte value.
         * PDF data is never passed through URLDecoder.
         */
        String body = new String(raw, StandardCharsets.ISO_8859_1);

        String[] parts = body.split(
            java.util.regex.Pattern.quote(boundary)
        );

        for (String part : parts) {

            int split = part.indexOf("\r\n\r\n");

            if (split < 0) continue;

            String headers = part.substring(0, split);
            String value = part.substring(split + 4);

            if (value.endsWith("\r\n")) {
                value = value.substring(0, value.length() - 2);
            }

            if (value.endsWith("--")) {
                value = value.substring(0, value.length() - 2);
            }

            String field = between(headers, "name=\"", "\"");

            if (field == null) continue;

            String filename = between(headers, "filename=\"", "\"");

            if (filename != null && !filename.isBlank()) {

                result.originalFileName =
                    Paths.get(filename).getFileName().toString();

                result.fileBytes =
                    value.getBytes(StandardCharsets.ISO_8859_1);

            } else {

                result.fields.put(field, value);
            }
        }

        return result;
    }

    static String between(String text, String start, String end) {

        int a = text.indexOf(start);

        if (a < 0) return null;

        a += start.length();

        int b = text.indexOf(end, a);

        return b < 0 ? null : text.substring(a, b);
    }

    static UserSession session(HttpExchange x) {

        String cookie = x.getRequestHeaders().getFirst("Cookie");

        if (cookie == null) return null;

        for (String item : cookie.split(";")) {

            String[] p = item.trim().split("=", 2);

            if (p.length == 2 && p[0].equals("SCH_SESSION")) {
                return sessions.get(p[1]);
            }
        }

        return null;
    }

    static void createSession(
            HttpExchange x, String role, String username) {

        String id = UUID.randomUUID().toString();

        sessions.put(id, new UserSession(role, username));

        x.getResponseHeaders().add(
            "Set-Cookie",
            "SCH_SESSION=" + id
            + "; Path=/; HttpOnly; SameSite=Lax"
        );
    }

    static void clearSession(HttpExchange x) {

        String cookie = x.getRequestHeaders().getFirst("Cookie");

        if (cookie != null) {

            for (String item : cookie.split(";")) {

                String[] p = item.trim().split("=", 2);

                if (p.length == 2 && p[0].equals("SCH_SESSION")) {
                    sessions.remove(p[1]);
                }
            }
        }

        x.getResponseHeaders().add(
            "Set-Cookie",
            "SCH_SESSION=; Path=/; Max-Age=0; HttpOnly; SameSite=Lax"
        );
    }

    static boolean allowed(HttpExchange x, String role) {

        UserSession s = session(x);

        return s != null && role.equals(s.role);
    }

    static void register(HttpExchange x) throws IOException {

        Map<String, String> d = readForm(x);

        String name = d.getOrDefault("studentName", "").trim();
        String usn = d.getOrDefault("usn", "").trim().toUpperCase();
        String dept = d.getOrDefault("department", "").trim();
        String user = d.getOrDefault("username", "").trim();
        String pass = d.getOrDefault("password", "");

        if (name.isEmpty() || usn.isEmpty() || dept.isEmpty()
                || user.isEmpty() || pass.isEmpty()) {

            send(x, 400, object(
                "message", "Please complete every registration field.",
                "data", null
            ));

            return;
        }

        if (!DEPARTMENTS.contains(dept)) {

            send(x, 400, object(
                "message", "Select a valid department.",
                "data", null
            ));

            return;
        }

        if (user.length() < 4 || pass.length() < 8) {

            send(x, 400, object(
                "message",
                "Username must have at least 4 characters and password at least 8 characters.",
                "data", null
            ));

            return;
        }

        if (students.containsKey(user.toLowerCase())) {

            send(x, 409, object(
                "message", "That username is already registered.",
                "data", null
            ));

            return;
        }

        for (Student s : students.values()) {

            if (s.usn.equalsIgnoreCase(usn)) {

                send(x, 409, object(
                    "message", "An account with that USN already exists.",
                    "data", null
                ));

                return;
            }
        }

        students.put(
            user.toLowerCase(),
            new Student(name, usn, dept, user, pass)
        );

        saveData();

        send(x, 201, object(
            "message", "Registration successful. You can now log in.",
            "data", null
        ));
    }

    static void login(HttpExchange x) throws IOException {

        Map<String, String> d = readForm(x);

        String role = d.getOrDefault("role", "").toUpperCase();
        String user = d.getOrDefault("username", "").trim();
        String pass = d.getOrDefault("password", "");

        boolean valid = false;
        Student student = null;

        String sessionUsername = user;

        if (role.equals("STUDENT")) {

            student = students.get(user.toLowerCase());

            if (student == null) {

                for (Student candidate : students.values()) {

                    if (candidate.usn.equalsIgnoreCase(user)) {
                        student = candidate;
                        break;
                    }
                }
            }

            valid = student != null && student.password.equals(pass);

            if (valid) {
                sessionUsername = student.username;
            }

        } else if (role.equals("OFFICE")) {

            valid = user.equals("officer")
                && pass.equals("Office@123");

        } else if (role.equals("ADMIN")) {

            valid = user.equals("admin")
                && pass.equals("Admin@123");
        }

        if (!valid) {

            send(x, 401, object(
                "message", "Incorrect role, username, or password.",
                "data", null
            ));

            return;
        }

        createSession(x, role, sessionUsername);

        send(x, 200, object(
            "message", "Login successful.",
            "data", userData(role, sessionUsername, student)
        ));
    }

    static Map<String, Object> userData(
            String role, String username, Student s) {

        Map<String, Object> m = new LinkedHashMap<>();

        m.put("role", role);
        m.put("username", username);

        if (s != null) {
            m.put("studentName", s.name);
            m.put("usn", s.usn);
            m.put("department", s.department);
        }

        return m;
    }

    static Student resolveStudent(UserSession user) {

        if (user == null || user.username == null
                || user.username.isBlank()) {
            return null;
        }

        Student student =
            students.get(user.username.toLowerCase(Locale.ROOT));

        if (student != null) return student;

        for (Student candidate : students.values()) {

            if (candidate != null && candidate.usn != null
                    && candidate.usn.equalsIgnoreCase(user.username)) {

                user.username = candidate.username;

                return candidate;
            }
        }

        return null;
    }

    static void me(HttpExchange x) throws IOException {

        UserSession s = session(x);

        if (s == null) {
            send(x, 401, object(
                "message", "Please log in.",
                "data", null
            ));
            return;
        }

        Student st = "STUDENT".equals(s.role)
            ? resolveStudent(s)
            : null;

        send(x, 200, object(
            "message", "Current user",
            "data", userData(s.role, s.username, st)
        ));
    }

    static void logout(HttpExchange x) throws IOException {

        clearSession(x);

        send(x, 200, object(
            "message", "Logged out.",
            "data", null
        ));
    }

    static void createCertificate(HttpExchange x)
            throws IOException {

        UserSession user = session(x);

        if (user == null || !"STUDENT".equals(user.role)) {

            send(x, 403, object(
                "message", "Only logged-in students can submit requests.",
                "data", null
            ));

            return;
        }

        UploadData upload = readMultipart(x);

        Map<String, String> d = upload.fields;

        Student s = resolveStudent(user);

        if (s == null || s.usn == null || s.usn.isBlank()) {

            send(x, 401, object(
                "message",
                "Your student account could not be matched. Log out and sign in again using your registered username.",
                "data", null
            ));

            return;
        }

        String type = d.getOrDefault("certificateType", "").trim();
        String purpose = d.getOrDefault("purpose", "").trim();
        String date = d.getOrDefault("expectedDate", "").trim();

        if (type.isEmpty() || purpose.isEmpty() || date.isEmpty()) {

            send(x, 400, object(
                "message", "Enter certificate type, purpose and expected date.",
                "data", null
            ));

            return;
        }

        try {
            LocalDate.parse(date);
        } catch (Exception e) {

            send(x, 400, object(
                "message", "Enter a valid expected date.",
                "data", null
            ));

            return;
        }

        String format = d.getOrDefault(
            "documentFormat", "Hardcopy"
        ).trim();

        if (!format.equals("Hardcopy")
                && !format.equals("Soft Copy")
                && !format.equals("Digital Signature")) {

            send(x, 400, object(
                "message",
                "Choose Hardcopy, Soft Copy, or Digital Signature.",
                "data", null
            ));

            return;
        }

        String savedName = "";

        if (format.equals("Hardcopy")) {

            String hard = d.getOrDefault(
                "hardCopyStatus", "Not Submitted"
            ).trim();

            if (!hard.equals("Hardcopy Submitted")
                    && !hard.equals("Not Submitted")) {

                send(x, 400, object(
                    "message", "Choose a valid hardcopy submission status.",
                    "data", null
                ));

                return;
            }

            d.put("hardCopyStatus", hard);

        } else if (format.equals("Soft Copy") || format.equals("Digital Signature")) {

            if (upload.originalFileName == null
                    || upload.originalFileName.isBlank()) {

                send(x, 400, object(
                    "message",
                    "Upload the PDF for the soft copy / digital signature request.",
                    "data", null
                ));

                return;
            }

            if (!upload.originalFileName.toLowerCase().endsWith(".pdf")) {

                send(x, 400, object(
                    "message", "Only PDF files can be uploaded.",
                    "data", null
                ));

                return;
            }

            if (upload.fileBytes.length > 10 * 1024 * 1024) {

                send(x, 400, object(
                    "message", "PDF must be 10 MB or smaller.",
                    "data", null
                ));

                return;
            }

            if (upload.fileBytes.length < 5
                    || !new String(
                        upload.fileBytes,
                        0,
                        Math.min(5, upload.fileBytes.length),
                        StandardCharsets.ISO_8859_1
                    ).equals("%PDF-")) {

                send(x, 400, object(
                    "message", "The uploaded file is not a valid PDF.",
                    "data", null
                ));

                return;
            }

            String doc = d.getOrDefault("documentName", "").trim();

            if (doc.isEmpty()) {

                send(x, 400, object(
                    "message", "Choose the document name.",
                    "data", null
                ));

                return;
            }

            d.put("digitalOption", format.equals("Soft Copy") ? "Soft Copy" : "Principal digital signature requested");
            d.put("hardCopyStatus", "Not Submitted");

            savedName = safePart(s.usn)
                + "_" + safePart(doc) + ".pdf";

            Path destination = UPLOAD_FOLDER.resolve(savedName);

            int count = 1;

            while (Files.exists(destination)) {

                savedName = safePart(s.usn)
                    + "_" + safePart(doc)
                    + "_" + count + ".pdf";

                destination = UPLOAD_FOLDER.resolve(savedName);

                count++;
            }

            Files.write(destination, upload.fileBytes);
        } else {
            String doc = d.getOrDefault("documentName", "").trim();
            if (doc.isEmpty()) {
                send(x, 400, object(
                    "message", "Choose the document name.",
                    "data", null
                ));
                return;
            }
            d.put("digitalOption", "Principal digital signature requested");
            d.put("hardCopyStatus", "Not Submitted");
            savedName = "";
        }

        CertificateRequest r = new CertificateRequest(
            nextId++, s, d, savedName
        );

        requests.add(r);

        saveData();

        send(x, 201, object(
            "message",
            "Certificate request submitted successfully. Request ID: CERT-" + r.id,
            "data", requestMap(r)
        ));
    }

    static void uploadSignedCertificate(HttpExchange x) throws IOException {
        UserSession user = session(x);
        if (user == null || !"OFFICE".equals(user.role)) {
            send(x, 403, object("message", "Only the Office account can upload the signed certificate.", "data", null));
            return;
        }
        String path = x.getRequestURI().getPath();
        String[] parts = path.split("/");
        int id;
        try { id = Integer.parseInt(parts[3]); }
        catch (Exception e) {
            send(x, 400, object("message", "Invalid request ID.", "data", null));
            return;
        }
        CertificateRequest found = null;
        for (CertificateRequest r : requests) if (r.id == id) { found = r; break; }
        if (found == null) {
            send(x, 404, object("message", "Certificate request not found.", "data", null));
            return;
        }
        if (!"Digital Signature".equals(found.documentFormat)) {
            send(x, 400, object("message", "This upload is only for Digital Signature requests.", "data", null));
            return;
        }
        UploadData upload = readMultipart(x);
        if (upload.originalFileName == null || !upload.originalFileName.toLowerCase(Locale.ROOT).endsWith(".pdf")
                || upload.fileBytes.length < 5 || upload.fileBytes.length > 10 * 1024 * 1024
                || !new String(upload.fileBytes, 0, Math.min(5, upload.fileBytes.length), StandardCharsets.ISO_8859_1).equals("%PDF-")) {
            send(x, 400, object("message", "Upload a valid PDF file up to 10 MB.", "data", null));
            return;
        }
        String saved = "CERT-" + found.id + "_Principal_Signed.pdf";
        Files.write(UPLOAD_FOLDER.resolve(saved), upload.fileBytes);
        found.signedFileName = saved;
        found.status = "Ready for Download";
        found.officeRemarks = "The digitally signed certificate is ready. Download the PDF from your dashboard.";
        found.updatedAt = LocalDateTime.now().toString();
        found.updatedBy = user.username;
        saveData();
        send(x, 200, object("message", "Signed certificate uploaded. The student can now download the PDF.", "data", requestMap(found)));
    }

    static String safePart(String value) {

        String s = value.trim()
            .replaceAll("[^A-Za-z0-9_-]+", "_")
            .replaceAll("_+", "_");

        return s.isEmpty() ? "Document" : s;
    }

    static void listCertificates(HttpExchange x)
            throws IOException {

        UserSession user = session(x);

        if (user == null) {

            send(x, 401, object(
                "message", "Please log in.",
                "data", null
            ));

            return;
        }

        String dept = queryValue(
            x.getRequestURI().getRawQuery(),
            "department"
        );

        List<Object> list = new ArrayList<>();

        for (CertificateRequest r : requests) {

            if (user.role.equals("STUDENT")
                    && !r.student.equalsIgnoreCase(user.username)) {
                continue;
            }

            if (user.role.equals("OFFICE")
                    && dept != null
                    && !dept.isBlank()
                    && !dept.equals(r.department)) {
                continue;
            }

            list.add(requestMap(r));
        }

        send(x, 200, object(
            "message", "Certificate requests",
            "data", list
        ));
    }

    static void updateCertificate(HttpExchange x)
            throws IOException {

        UserSession user = session(x);

        if (user == null || !user.role.equals("OFFICE")) {

            send(x, 403, object(
                "message", "Only the Office account can update certificate requests.",
                "data", null
            ));

            return;
        }

        String path = x.getRequestURI().getPath();

        int id;

        try {
            id = Integer.parseInt(
                path.substring(path.lastIndexOf('/') + 1)
            );
        } catch (Exception e) {

            send(x, 400, object(
                "message", "Invalid request ID.",
                "data", null
            ));

            return;
        }

        Map<String, String> d = readForm(x);

        CertificateRequest found = null;

        for (CertificateRequest r : requests) {
            if (r.id == id) {
                found = r;
                break;
            }
        }

        if (found == null) {

            send(x, 404, object(
                "message", "Certificate request not found.",
                "data", null
            ));

            return;
        }

        String status = d.getOrDefault("status", found.status);

        if (!STATUSES.contains(status)) {

            send(x, 400, object(
                "message", "Choose a valid status.",
                "data", null
            ));

            return;
        }

        found.status = status;

        String date = d.getOrDefault("expectedDate", "").trim();

        if (!date.isEmpty()) {

            try {
                LocalDate.parse(date);
                found.expectedDate = date;
            } catch (Exception e) {

                send(x, 400, object(
                    "message", "Enter a valid expected date.",
                    "data", null
                ));

                return;
            }
        }

        found.officeRemarks =
            d.getOrDefault("officeRemarks", "").trim();

        found.requiredDocs.clear();

        String docs = d.getOrDefault("requiredDocs", "");

        if (!docs.isBlank()) {

            for (String doc : docs.split("\\|\\|")) {

                if (!doc.isBlank()) {
                    found.requiredDocs.add(doc.trim());
                }
            }
        }

        found.updatedAt = LocalDateTime.now().toString();
        found.updatedBy = user.username;

        saveData();

        send(x, 200, object(
            "message", "Request CERT-" + id + " updated successfully.",
            "data", requestMap(found)
        ));
    }

    static void cancelCertificate(HttpExchange x)
            throws IOException {

        UserSession user = session(x);

        if (user == null || !user.role.equals("STUDENT")) {

            send(x, 403, object(
                "message", "Only students can cancel their own requests.",
                "data", null
            ));

            return;
        }

        int id;

        try {
            id = Integer.parseInt(
                x.getRequestURI().getPath().substring(
                    x.getRequestURI().getPath().lastIndexOf('/') + 1
                )
            );
        } catch (Exception e) {

            send(x, 400, object(
                "message", "Invalid request ID.",
                "data", null
            ));

            return;
        }

        CertificateRequest found = null;

        for (CertificateRequest r : requests) {

            if (r.id == id
                    && r.student.equalsIgnoreCase(user.username)) {
                found = r;
                break;
            }
        }

        if (found == null) {

            send(x, 404, object(
                "message", "Your certificate request was not found.",
                "data", null
            ));

            return;
        }

        if (!"Submitted".equals(found.status)) {

            send(x, 409, object(
                "message",
                "A request can only be cancelled before office verification begins.",
                "data", null
            ));

            return;
        }

        if (found.fileName != null && !found.fileName.isBlank()) {

            Files.deleteIfExists(
                UPLOAD_FOLDER.resolve(
                    Paths.get(found.fileName).getFileName()
                )
            );
        }

        requests.remove(found);

        saveData();

        send(x, 200, object(
            "message", "Certificate request cancelled.",
            "data", null
        ));
    }

    static void resetPassword(HttpExchange x)
            throws IOException {

        Map<String, String> d = readForm(x);

        String username = d.getOrDefault("username", "").trim();
        String usn = d.getOrDefault("usn", "").trim();
        String pass = d.getOrDefault("newPassword", "");

        Student found = students.get(username.toLowerCase());

        if (found == null || !found.usn.equalsIgnoreCase(usn)) {

            send(x, 404, object(
                "message", "Registered username and USN do not match.",
                "data", null
            ));

            return;
        }

        if (pass.length() < 8) {

            send(x, 400, object(
                "message", "Password must contain at least 8 characters.",
                "data", null
            ));

            return;
        }

        found.password = pass;

        saveData();

        send(x, 200, object(
            "message", "Password reset successfully.",
            "data", null
        ));
    }

    static synchronized void exportExcel() throws IOException {

        StringBuilder xml = new StringBuilder();

        xml.append("<?xml version=\"1.0\"?>")
           .append("<?mso-application progid=\"Excel.Sheet\"?>")
           .append("<Workbook xmlns=\"urn:schemas-microsoft-com:office:spreadsheet\" ")
           .append("xmlns:ss=\"urn:schemas-microsoft-com:office:spreadsheet\">");

        // Account overview: never export passwords to the spreadsheet.
        xml.append("<Worksheet ss:Name=\"Accounts\"><Table>");
        excelRow(xml, "Role", "Username", "Student Name", "USN", "Department", "Created At");
        excelRow(xml, "OFFICE", "officer", "", "", "", "Built-in office account");
        excelRow(xml, "ADMIN", "admin", "", "", "", "Built-in administrator account");
        for (Student st : students.values()) {
            excelRow(xml, "STUDENT", st.username, st.name, st.usn, st.department, st.createdAt);
        }
        xml.append("</Table></Worksheet>");

        xml.append("<Worksheet ss:Name=\"Departments\"><Table>");
        excelRow(xml, "Department", "Registered Students", "Certificate Requests");
        for (String department : DEPARTMENTS) {
            int studentCount = 0;
            int requestCount = 0;
            for (Student st : students.values()) {
                if (department.equals(st.department)) studentCount++;
            }
            for (CertificateRequest request : requests) {
                if (department.equals(request.department)) requestCount++;
            }
            excelRow(xml, department, String.valueOf(studentCount), String.valueOf(requestCount));
        }
        xml.append("</Table></Worksheet>");

        xml.append("<Worksheet ss:Name=\"Students\"><Table>");

        excelRow(
            xml,
            "Student Name", "USN", "Department",
            "Username", "Registered At"
        );

        for (Student st : students.values()) {

            excelRow(
                xml,
                st.name, st.usn, st.department,
                st.username, st.createdAt
            );
        }

        xml.append("</Table></Worksheet>");

        xml.append("<Worksheet ss:Name=\"Certificate Requests\"><Table>");

        excelRow(
            xml,
            "Request ID", "Student Name", "USN", "Department",
            "Certificate Type", "Purpose", "Status",
            "Document Format", "Hardcopy Status", "Digital Option",
            "Document Name", "Uploaded PDF", "Office Signed PDF", "Expected Date",
            "Submitted At", "Office Remarks", "Required Documents",
            "Updated By", "Updated At"
        );

        for (CertificateRequest r : requests) {

            excelRow(
                xml,
                "CERT-" + r.id,
                r.studentName,
                r.usn,
                r.department,
                r.certificateType,
                r.purpose,
                r.status,
                r.documentFormat,
                r.hardCopyStatus,
                r.digitalOption,
                r.documentName,
                r.fileName,
                r.signedFileName,
                r.expectedDate,
                r.submittedAt,
                r.officeRemarks,
                String.join(
                    ", ",
                    r.requiredDocs == null
                        ? Collections.emptyList()
                        : r.requiredDocs
                ),
                r.updatedBy,
                r.updatedAt
            );
        }

        xml.append("</Table></Worksheet></Workbook>");

        Files.write(
            EXCEL_FILE,
            xml.toString().getBytes(StandardCharsets.UTF_8)
        );
    }

    static void excelRow(StringBuilder xml, String... values) {

        xml.append("<Row>");

        for (String value : values) {

            xml.append("<Cell><Data ss:Type=\"String\">")
               .append(xmlEscape(value))
               .append("</Data></Cell>");
        }

        xml.append("</Row>");
    }

    static String xmlEscape(String value) {

        if (value == null) return "";

        return value.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;");
    }

    static void adminStudents(HttpExchange x)
            throws IOException {

        if (!allowed(x, "ADMIN")) {

            send(x, 403, object(
                "message", "Administrator access required.",
                "data", null
            ));

            return;
        }

        List<Object> list = new ArrayList<>();

        for (Student s : students.values()) {

            Map<String, Object> m = new LinkedHashMap<>();

            m.put("studentName", s.name);
            m.put("usn", s.usn);
            m.put("department", s.department);
            m.put("username", s.username);
            m.put("createdAt", s.createdAt);

            list.add(m);
        }

        send(x, 200, object(
            "message", "Registered students",
            "data", list
        ));
    }

    static void adminSummary(HttpExchange x)
            throws IOException {

        if (!allowed(x, "ADMIN")) {

            send(x, 403, object(
                "message", "Administrator access required.",
                "data", null
            ));

            return;
        }

        Map<String, Object> m = new LinkedHashMap<>();

        m.put("total", requests.size());
        m.put("registeredStudents", students.size());

        long overdue = 0;

        Map<String, Long> byType = new TreeMap<>();
        Map<String, Long> byDept = new LinkedHashMap<>();

        for (String d : DEPARTMENTS) {
            byDept.put(d, 0L);
        }

        for (String status : STATUSES) {

            long n = requests.stream()
                .filter(r -> r.status.equals(status))
                .count();

            m.put(status, n);
        }

        for (CertificateRequest r : requests) {

            byType.put(
                r.certificateType,
                byType.getOrDefault(r.certificateType, 0L) + 1
            );

            byDept.put(
                r.department,
                byDept.getOrDefault(r.department, 0L) + 1
            );

            if (!r.status.equals("Collected")
                    && !r.status.equals("Rejected")
                    && LocalDate.parse(r.expectedDate)
                        .isBefore(LocalDate.now())) {

                overdue++;
            }
        }

        m.put("overdue", overdue);
        m.put("byCertificateType", byType);
        m.put("byDepartment", byDept);

        send(x, 200, object(
            "message", "Admin monitoring summary",
            "data", m
        ));
    }

    static Map<String, Object> requestMap(CertificateRequest r) {

        Map<String, Object> m = new LinkedHashMap<>();

        m.put("id", r.id);
        m.put("student", r.student);
        m.put("studentName", r.studentName);
        m.put("usn", r.usn);
        m.put("department", r.department);
        m.put("certificateType", r.certificateType);
        m.put("purpose", r.purpose);
        m.put("status", r.status);
        m.put("submittedAt", r.submittedAt);
        m.put("originalExpectedDate", r.originalExpectedDate);
        m.put("expectedDate", r.expectedDate);
        m.put("officeRemarks", r.officeRemarks);
        m.put("updatedAt", r.updatedAt);
        m.put("updatedBy", r.updatedBy);
        m.put("softCopy", r.softCopy);

        m.put(
            "documentFormat",
            r.documentFormat == null
                ? (r.softCopy
                    ? "Soft Copy"
                    : "Hardcopy")
                : r.documentFormat
        );

        m.put(
            "hardCopyStatus",
            r.hardCopyStatus == null
                ? "Not Submitted"
                : r.hardCopyStatus
        );

        m.put(
            "digitalOption",
            r.digitalOption == null ? "" : r.digitalOption
        );

        m.put("fileName", r.fileName);
        m.put("signedFileName", r.signedFileName == null ? "" : r.signedFileName);
        m.put("documentName", r.documentName);
        m.put("requiredDocs", r.requiredDocs);

        m.put(
            "officeUpdated",
            r.updatedBy != null
                && r.updatedBy.equalsIgnoreCase("officer")
        );

        return m;
    }

    static String queryValue(String query, String key) {

        if (query == null) return null;

        for (String p : query.split("&")) {

            String[] a = p.split("=", 2);

            if (a.length == 2 && a[0].equals(key)) {

                try {
                    return URLDecoder.decode(a[1], "UTF-8");
                } catch (Exception ignored) {
                }
            }
        }

        return null;
    }

    static Map<String, Object> object(
            String k1, Object v1, String k2, Object v2) {

        Map<String, Object> m = new LinkedHashMap<>();

        m.put(k1, v1);
        m.put(k2, v2);

        return m;
    }

    static void send(HttpExchange x, int code, Object data)
            throws IOException {

        byte[] b = json(data).getBytes(StandardCharsets.UTF_8);

        x.getResponseHeaders().set(
            "Content-Type", "application/json; charset=UTF-8"
        );

        x.sendResponseHeaders(code, b.length);

        try (OutputStream out = x.getResponseBody()) {
            out.write(b);
        }
    }

    static void sendText(HttpExchange x, int code, String text)
            throws IOException {

        byte[] b = text.getBytes(StandardCharsets.UTF_8);

        x.getResponseHeaders().set(
            "Content-Type", "text/plain; charset=UTF-8"
        );

        x.sendResponseHeaders(code, b.length);

        try (OutputStream out = x.getResponseBody()) {
            out.write(b);
        }
    }

    static String json(Object value) {

        if (value == null) return "null";

        if (value instanceof String) {
            return "\"" + escape((String) value) + "\"";
        }

        if (value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }

        if (value instanceof Map) {

            StringJoiner j = new StringJoiner(",", "{", "}");

            for (Object entryObj : ((Map<?, ?>) value).entrySet()) {

                Map.Entry<?, ?> e = (Map.Entry<?, ?>) entryObj;

                j.add(
                    json(String.valueOf(e.getKey()))
                    + ":" + json(e.getValue())
                );
            }

            return j.toString();
        }

        if (value instanceof Iterable) {

            StringJoiner j = new StringJoiner(",", "[", "]");

            for (Object item : (Iterable<?>) value) {
                j.add(json(item));
            }

            return j.toString();
        }

        return json(value.toString());
    }

    static String escape(String s) {

        return s.replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t");
    }
}