package com.paysplit.destination.controller;

import com.paysplit.common.PageResponse;
import com.paysplit.common.Paging;
import com.paysplit.config.CurrentUser;
import com.paysplit.destination.dto.CreateDestinationRequest;
import com.paysplit.destination.dto.DestinationResponse;
import com.paysplit.destination.dto.PreviewRequest;
import com.paysplit.destination.dto.PreviewResponse;
import com.paysplit.destination.dto.UpdateDestinationRequest;
import com.paysplit.destination.entity.DestinationStatus;
import com.paysplit.destination.service.DestinationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Destinations")
@RequestMapping("/api/v1/destinations")
public class DestinationController {
    private final DestinationService destinations;

    public DestinationController(DestinationService destinations) {
        this.destinations = destinations;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a destination",
            description = "type is your label (e.g. Emergency). Choose valueType first (FIXED cash or PERCENTAGE of gross), "
                    + "then value, then the target (EXTERNAL_ACCOUNT or PAYSPLIT_PORTFOLIO). Active percentages may total at most 100. "
                    + "Send an Idempotency-Key header to make retries safe.")
    public DestinationResponse create(@Valid @RequestBody CreateDestinationRequest request,
                                      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return DestinationResponse.from(destinations.create(CurrentUser.id(), request, idempotencyKey));
    }

    @GetMapping
    @Operation(summary = "My destinations")
    public PageResponse<DestinationResponse> list(@RequestParam(required = false) DestinationStatus status,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(destinations.list(CurrentUser.id(), status,
                Paging.of(page, size, Sort.by("priority", "createdAt"))), DestinationResponse::from);
    }

    @GetMapping("/{id}")
    @Operation(summary = "One of my destinations")
    public DestinationResponse get(@PathVariable UUID id) {
        return DestinationResponse.from(destinations.get(CurrentUser.id(), id));
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Change a destination", description = "Only future executions are affected; past executions keep their snapshot.")
    public DestinationResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateDestinationRequest request) {
        return DestinationResponse.from(destinations.update(CurrentUser.id(), id, request));
    }

    @PostMapping("/{id}/activate")
    @Operation(summary = "Activate a destination")
    public DestinationResponse activate(@PathVariable UUID id) {
        return DestinationResponse.from(destinations.setStatus(CurrentUser.id(), id, DestinationStatus.ACTIVE));
    }

    @PostMapping("/{id}/deactivate")
    @Operation(summary = "Deactivate a destination", description = "Unsent payments to it are skipped and their funds released.")
    public DestinationResponse deactivate(@PathVariable UUID id) {
        return DestinationResponse.from(destinations.setStatus(CurrentUser.id(), id, DestinationStatus.INACTIVE));
    }

    @PostMapping("/preview")
    @Operation(summary = "Preview a split", description = "Runs the split engine on a hypothetical salary with your current destinations. Nothing is stored.")
    public PreviewResponse preview(@Valid @RequestBody PreviewRequest request) {
        return destinations.preview(CurrentUser.id(), request.salary());
    }
}
