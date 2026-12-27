package com.englishteacherhub.api.service.professor;

import com.englishteacherhub.api.domain.professor.Login;
import com.englishteacherhub.api.domain.professor.ProfessorRepository;
import com.englishteacherhub.api.domain.professor.Papel;
import jakarta.validation.Validator;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class Provisionamento implements ApplicationRunner {
    private final ProfessorRepository professores;
    private final PasswordEncoder encoder;
    private final Validator validator;

    @Value("${hub.professor.email}")
    private String email;

    @Value("${hub.professor.senha}")
    private String senha;

    @Override
    @Transactional
    public void run(ApplicationArguments argumentos) {
        if (professores.existsByPapel(Papel.ADMIN)) {
            return;
        }

        String normalizado = email.strip().toLowerCase(Locale.ROOT);
        if (!validator.validate(new Login(normalizado, senha)).isEmpty()
                || senha.length() < 12 || senha.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException("Configure PROFESSOR_EMAIL e PROFESSOR_PASSWORD "
                    + "(mínimo de 12 caracteres, máximo de 72 bytes).");
        }
        professores.provisionar(normalizado, encoder.encode(senha));
        if (!professores.existsByPapel(Papel.ADMIN))
            throw new IllegalStateException("Configure PROFESSOR_EMAIL distinto do e-mail do professor legado.");
    }
}
