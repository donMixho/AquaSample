package com.aldemar.aquasample.backend;

import java.util.List;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/** Cuentas iniciales: las mismas que la app reconoce sin conexión (RolePolicy en AuthRepository.kt). */
@Component
public class UserAccountSeed implements CommandLineRunner {
    private final UserAccountRepository repo;

    public UserAccountSeed(UserAccountRepository repo) { this.repo = repo; }

    @Override
    public void run(String... args) {
        if (repo.count() > 0) return;
        repo.saveAll(List.of(
                new UserAccount("anto.supervisor@aldemar.cl", "Supervisor ALDEMAR", "SUPERVISOR", true),
                new UserAccount("anto.rivas@duocuc.cl", "Antoine Rivas", "SUPERVISOR", true),
                new UserAccount("analista@aldemar.cl", "Analista ALDEMAR", "ANALYST", true)));
    }
}
