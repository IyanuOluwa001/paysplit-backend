package com.paysplit.user.controller;

import com.paysplit.config.CurrentUser;
import com.paysplit.user.dto.UpdateProfileRequest;
import com.paysplit.user.dto.UserResponse;
import com.paysplit.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Users")
@RequestMapping("/api/v1/users/me")
public class UserController {
    private final UserService users;

    public UserController(UserService users) {
        this.users = users;
    }

    @GetMapping
    @Operation(summary = "My profile", description = "Includes the simulated virtual account number salaries are paid into.")
    public UserResponse me() {
        return UserResponse.from(users.get(CurrentUser.id()));
    }

    @PatchMapping
    @Operation(summary = "Update my name")
    public UserResponse update(@Valid @RequestBody UpdateProfileRequest request) {
        return UserResponse.from(users.updateProfile(CurrentUser.id(), request));
    }
}
