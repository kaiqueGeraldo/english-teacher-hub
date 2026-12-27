package com.englishteacherhub.api.infra.security;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
import com.englishteacherhub.api.domain.professor.Papel;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
    private static final String EMISSOR = "english-teacher-hub";
    private final Algorithm algoritmo;
    private final JWTVerifier verificador;

    public JwtService(@Value("${hub.jwt-secret}") String segredo) {
        if (segredo.isBlank() || segredo.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("Defina JWT_SECRET com pelo menos 32 bytes.");
        }
        algoritmo = Algorithm.HMAC256(segredo);
        verificador = JWT.require(algoritmo).withIssuer(EMISSOR).withClaimPresence("sub").withClaimPresence("papel")
                .withClaimPresence("exp").build();
    }

    public String emitir(UUID id, Papel papel) {
        Instant agora = java.time.Clock.systemUTC().instant();
        return JWT.create().withIssuer(EMISSOR).withSubject(id.toString()).withClaim("papel", papel.name())
                .withIssuedAt(agora).withExpiresAt(agora.plus(Duration.ofHours(24))).sign(algoritmo);
    }

    public record Claims(UUID id, Papel papel) {}

    public Claims validar(String token) {
        var dados = verificador.verify(token);
        String papel = dados.getClaim("papel").asString();
        if (dados.getSubject() == null || papel == null) throw new IllegalArgumentException("Identidade inválida.");
        return new Claims(UUID.fromString(dados.getSubject()), Papel.valueOf(papel));
    }
}
