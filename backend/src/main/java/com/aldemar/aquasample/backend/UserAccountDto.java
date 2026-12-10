package com.aldemar.aquasample.backend;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Contrato idéntico a UserAccountDto de AquaSampleBackendApi.kt. */
public record UserAccountDto(
        @NotBlank @Email @Size(max = 120) String email,
        @Size(max = 100) String displayName,
        @NotBlank String role,
        boolean active) {

    static UserAccountDto from(UserAccount a) {
        return new UserAccountDto(a.getEmail(), a.getDisplayName(), a.getRole(), a.isActive());
    }
}
