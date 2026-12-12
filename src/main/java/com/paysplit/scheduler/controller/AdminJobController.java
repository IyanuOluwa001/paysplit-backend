package com.paysplit.scheduler.controller;

import com.paysplit.common.NotFoundException;
import com.paysplit.common.PageResponse;
import com.paysplit.common.Paging;
import com.paysplit.scheduler.dto.JobResponse;
import com.paysplit.scheduler.entity.JobStatus;
import com.paysplit.scheduler.repository.ScheduledJobRepository;
import com.paysplit.scheduler.service.JobService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Admin")
@RequestMapping("/api/v1/admin/jobs")
public class AdminJobController {
    private final ScheduledJobRepository repository;
    private final JobService jobs;

    public AdminJobController(ScheduledJobRepository repository, JobService jobs) {
        this.repository = repository;
        this.jobs = jobs;
    }

    @GetMapping
    @Operation(summary = "Background jobs by status (ADMIN)", description = "Use status=DEAD to see jobs that ran out of retries.")
    public PageResponse<JobResponse> list(@RequestParam(defaultValue = "DEAD") JobStatus status,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "50") int size) {
        return PageResponse.of(repository.findByStatus(status,
                Paging.of(page, size, Sort.by(Sort.Direction.DESC, "updatedAt"))), JobResponse::from);
    }

    @PostMapping("/{id}/requeue")
    @Operation(summary = "Give a DEAD job a fresh set of attempts (ADMIN)")
    public JobResponse requeue(@PathVariable UUID id) {
        if (!jobs.requeue(id)) {
            throw new NotFoundException("Dead job");
        }
        return JobResponse.from(repository.findById(id).orElseThrow());
    }
}
