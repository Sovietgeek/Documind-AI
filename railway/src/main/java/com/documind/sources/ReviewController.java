package com.documind.sources;

import com.documind.sources.RouteExtractor.Route;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.concurrent.Semaphore;

@RestController
class ReviewController {
    private final RouteExtractor extractor;
    private final Semaphore parserSlot = new Semaphore(1);

    ReviewController(RouteExtractor extractor) {
        this.extractor = extractor;
    }

    @GetMapping("/health")
    String health() {
        return "UP";
    }

    record Evidence(List<Route> handlers, List<Route> claims) {}

    @PostMapping(value = "/review", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    ResponseEntity<?> review(@RequestParam String controller, @RequestParam String guide) {
        if (controller.isBlank() || guide.isBlank()) {
            return ResponseEntity.badRequest().body("Enter both sources.");
        }
        if (controller.length() > 12000 || guide.length() > 12000) {
            return ResponseEntity.status(413).body("Limit each source to 12,000 characters.");
        }
        if (!parserSlot.tryAcquire()) {
            return ResponseEntity.status(429).body("Another review is running. Retry shortly.");
        }
        try {
            return ResponseEntity.ok(new Evidence(extractor.javaRoutes(controller), extractor.markdown(guide)));
        } catch (IllegalArgumentException invalidSource) {
            return ResponseEntity.badRequest().body("Check the Java syntax and try again.");
        } finally {
            parserSlot.release();
        }
    }
}
