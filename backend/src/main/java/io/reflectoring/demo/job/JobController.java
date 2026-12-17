package io.reflectoring.demo.job;

import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/jobs")
public class JobController {

    private final JobRepository jobs;
    private final UserRepository users;

    public JobController(JobRepository jobs, UserRepository users) {
        this.jobs = jobs;
        this.users = users;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public JobResponse create(@AuthenticationPrincipal Jwt jwt,
                              @Valid @RequestBody JobRequest request) {
        Job job = new Job();
        job.setCustomer(currentUser(jwt));
        job.setTrade(request.trade());
        job.setTitle(request.title().trim());
        job.setDescription(request.description().trim());
        job.setArea(request.area().trim());
        return toResponse(jobs.save(job));
    }

    @GetMapping("/mine")
    public List<JobResponse> mine(@AuthenticationPrincipal Jwt jwt) {
        return jobs.findByCustomerOrderByCreatedAtDesc(currentUser(jwt))
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @GetMapping("/{id}")
    public JobResponse getById(@PathVariable Long id) {
        return jobs.findById(id)
                .map(this::toResponse)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found"));
    }

    private User currentUser(Jwt jwt) {
        return users.findByEmail(jwt.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));
    }

    private JobResponse toResponse(Job j) {
        return new JobResponse(
                j.getId(),
                j.getCustomer().getId(),
                j.getTrade(),
                j.getTitle(),
                j.getDescription(),
                j.getArea(),
                j.getStatus(),
                j.getCreatedAt());
    }
}