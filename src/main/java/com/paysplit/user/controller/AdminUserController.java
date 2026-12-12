package com.paysplit.user.controller;

import com.paysplit.common.PageResponse;
import com.paysplit.common.Paging;
import com.paysplit.config.CurrentUser;
import com.paysplit.user.dto.UserResponse;
import com.paysplit.user.dto.VerificationDecisionRequest;
import com.paysplit.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Admin")
@RequestMapping("/api/v1/admin/users")
public class AdminUserController {
    private final UserService users;

    public AdminUserController(UserService users) {
        this.users = users;
    }

    @GetMapping
    @Operation(summary = "List users (ADMIN)")
    public PageResponse<UserResponse> list(@RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(users.list(Paging.of(page, size, Sort.by("createdAt"))), UserResponse::from);
    }

    @PatchMapping("/{id}/verification")
    @Operation(summary = "Approve or reject simulated identity verification (ADMIN)",
            description = "Users can never verify themselves. Income is only accepted for VERIFIED users.")
    public UserResponse decide(@PathVariable UUID id, @Valid @RequestBody VerificationDecisionRequest request) {
        return UserResponse.from(users.decideVerification(CurrentUser.id(), id, request.status(), request.reason()));
    }
}
