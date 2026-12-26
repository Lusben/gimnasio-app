package com.gimnasio.security;

import com.gimnasio.usuario.Rol;
import com.gimnasio.usuario.Usuario;
import com.gimnasio.usuario.UsuarioRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Opt-in development seeder that configures local demo and admin accounts.
 * Disabled by default; enable only in local development via app.dev-seed.enabled=true.
 */
@Component
@ConditionalOnProperty(name = "app.dev-seed.enabled", havingValue = "true")
public class DevUserSeeder implements CommandLineRunner {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;

    public DevUserSeeder(UsuarioRepository usuarioRepository, PasswordEncoder passwordEncoder) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        upsertUser("demo@gimnasio.local", "Usuario Demo", "demo1234", Rol.USER);
        upsertUser("admin@gimnasio.local", "Admin Local", "admin1234", Rol.ADMIN);
    }

    private void upsertUser(String email, String nombre, String rawPassword, Rol rol) {
        usuarioRepository.findByEmailIgnoreCase(email).ifPresentOrElse(
                existing -> {
                    existing.setPasswordHash(passwordEncoder.encode(rawPassword));
                    existing.setRol(rol);
                    usuarioRepository.save(existing);
                },
                () -> usuarioRepository.save(
                        new Usuario(email, nombre, passwordEncoder.encode(rawPassword), rol)));
    }
}
