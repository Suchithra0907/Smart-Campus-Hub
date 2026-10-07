package com.smartcampushub;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDateTime;
import java.util.*;
@SpringBootApplication
@RestController
@CrossOrigin(origins = "*")
public class Main {
    // =========================
    // DATA
    // =========================
    static List<Map<String, Object>> requests = new ArrayList<>();
    static List<Map<String, String>> services = new ArrayList<>();
    static int requestCounter = 1001;
    // =========================
    // MAIN
    // =========================
    public static void main(String[] args) {
        SpringApplication.run(Main.class, args);
    }

    // =========================
    // STARTUP DATA
    // =========================

    @jakarta.annotation.PostConstruct
    public void initialize() {

        services.add(service(
                "Bonafide Certificate",
                "Certificate",
                "Scholarship, internship, education loan and other purposes"
        ));

        services.add(service(
                "No Objection Certificate",
                "Certificate",
                "Internship, higher studies and other requirements"
        ));

        services.add(service(
                "Transcript",
                "Academic",
                "Higher studies and official academic purposes"
        ));

        services.add(service(
                "Migration Certificate",
                "Academic",
                "For students moving to another institution"
        ));

        services.add(service(
                "Student Verification",
                "Verification",
                "Verification of student status"
        ));
    }

    // =========================
    // SERVICES
    // =========================

    private Map<String, String> service(
            String name,
            String category,
            String description
    ) {

        Map<String, String> s = new HashMap<>();

        s.put("name", name);
        s.put("category", category);
        s.put("description", description);

        return s;
    }

    @GetMapping("/api/services")
    public List<Map<String, String>> getServices() {

        return services;
    }

    // =========================
    // CREATE REQUEST
    // =========================

    @PostMapping("/api/requests")
    public Map<String, Object> createRequest(
            @RequestBody Map<String, String> data
    ) {

        String id =
                "SCH-" + requestCounter++;

        Map<String, Object> request =
                new LinkedHashMap<>();

        request.put("id", id);

        request.put(
                "studentName",
                data.getOrDefault("studentName", "Student")
        );

        request.put(
                "studentId",
                data.getOrDefault("studentId", "STU001")
        );

        request.put(
                "service",
                data.getOrDefault("service", "Unknown")
        );

        request.put(
                "purpose",
                data.getOrDefault("purpose", "")
        );

        request.put(
                "deliveryType",
                data.getOrDefault("deliveryType", "PHYSICAL")
        );

        request.put(
                "status",
                "SUBMITTED"
        );

        request.put(
                "expectedDate",
                "-"
        );

        request.put(
                "expectedTime",
                "-"
        );

        request.put(
                "location",
                "-"
        );

        request.put(
                "counter",
                "-"
        );

        request.put(
                "token",
                "-"
        );

        request.put(
                "remarks",
                "Your request has been submitted."
        );

        request.put(
                "createdAt",
                LocalDateTime.now().toString()
        );

        requests.add(request);

        return request;
    }

    // =========================
    // GET ALL REQUESTS
    // =========================

    @GetMapping("/api/requests")
    public List<Map<String, Object>> getRequests() {

        return requests;
    }

    // =========================
    // GET STUDENT REQUESTS
    // =========================

    @GetMapping("/api/requests/student/{studentId}")
    public List<Map<String, Object>> getStudentRequests(
            @PathVariable String studentId
    ) {

        List<Map<String, Object>> result =
                new ArrayList<>();

        for (Map<String, Object> request : requests) {

            if (studentId.equals(request.get("studentId"))) {

                result.add(request);
            }
        }

        return result;
    }

    // =========================
    // GET ONE REQUEST
    // =========================

    @GetMapping("/api/requests/{id}")
    public Map<String, Object> getRequest(
            @PathVariable String id
    ) {

        for (Map<String, Object> request : requests) {

            if (id.equals(request.get("id"))) {

                return request;
            }
        }

        return Map.of(
                "error",
                "Request not found"
        );
    }

    // =========================
    // UPDATE STATUS
    // =========================

    @PutMapping("/api/requests/{id}/status")
    public Map<String, Object> updateStatus(
            @PathVariable String id,
            @RequestBody Map<String, String> data
    ) {

        for (Map<String, Object> request : requests) {

            if (id.equals(request.get("id"))) {

                String status =
                        data.getOrDefault(
                                "status",
                                "UNDER_REVIEW"
                        );

                request.put(
                        "status",
                        status
                );

                request.put(
                        "remarks",
                        data.getOrDefault(
                                "remarks",
                                "Status updated by officer."
                        )
                );

                request.put(
                        "updatedAt",
                        LocalDateTime.now().toString()
                );

                return request;
            }
        }

        return Map.of(
                "error",
                "Request not found"
        );
    }

    // =========================
    // SCHEDULE COLLECTION
    // =========================

    @PutMapping("/api/requests/{id}/schedule")
    public Map<String, Object> scheduleCollection(
            @PathVariable String id,
            @RequestBody Map<String, String> data
    ) {

        for (Map<String, Object> request : requests) {

            if (id.equals(request.get("id"))) {

                request.put(
                        "expectedDate",
                        data.getOrDefault(
                                "date",
                                "-"
                        )
                );

                request.put(
                        "expectedTime",
                        data.getOrDefault(
                                "time",
                                "-"
                        )
                );

                request.put(
                        "location",
                        data.getOrDefault(
                                "location",
                                "-"
                        )
                );

                request.put(
                        "counter",
                        data.getOrDefault(
                                "counter",
                                "-"
                        )
                );

                request.put(
                        "token",
                        data.getOrDefault(
                                "token",
                                "-"
                        )
                );

                request.put(
                        "remarks",
                        data.getOrDefault(
                                "remarks",
                                "Collection details updated."
                        )
                );

                request.put(
                        "status",
                        "READY"
                );

                request.put(
                        "updatedAt",
                        LocalDateTime.now().toString()
                );

                return request;
            }
        }

        return Map.of(
                "error",
                "Request not found"
        );
    }

    // =========================
    // MARK COLLECTED
    // =========================

    @PutMapping("/api/requests/{id}/collect")
    public Map<String, Object> collectRequest(
            @PathVariable String id
    ) {

        for (Map<String, Object> request : requests) {

            if (id.equals(request.get("id"))) {

                request.put(
                        "status",
                        "COLLECTED"
                );

                request.put(
                        "collectedAt",
                        LocalDateTime.now().toString()
                );

                request.put(
                        "remarks",
                        "Document collected successfully."
                );

                return request;
            }
        }

        return Map.of(
                "error",
                "Request not found"
        );
    }

    // =========================
    // ADMIN DASHBOARD
    // =========================

    @GetMapping("/api/admin/dashboard")
    public Map<String, Integer> dashboard() {

        int submitted = 0;
        int review = 0;
        int preparing = 0;
        int ready = 0;
        int collected = 0;
        int delayed = 0;

        for (Map<String, Object> request : requests) {

            String status =
                    String.valueOf(
                            request.get("status")
                    );

            switch (status) {

                case "SUBMITTED" ->
                        submitted++;

                case "UNDER_REVIEW" ->
                        review++;

                case "PREPARING" ->
                        preparing++;

                case "READY" ->
                        ready++;

                case "COLLECTED" ->
                        collected++;

                case "DELAYED" ->
                        delayed++;
            }
        }

        Map<String, Integer> result =
                new LinkedHashMap<>();

        result.put("total", requests.size());
        result.put("submitted", submitted);
        result.put("underReview", review);
        result.put("preparing", preparing);
        result.put("ready", ready);
        result.put("collected", collected);
        result.put("delayed", delayed);

        return result;
    }
}