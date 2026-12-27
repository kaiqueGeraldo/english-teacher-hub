package com.englishteacherhub.api.infra.security;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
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
        verificador = JWT.require(algoritmo).withIssuer(EMISSOR).withSubject("1")
                .withClaimPresence("exp").build();
    }

    public String emitir() {
        Instant agora = java.time.Clock.systemUTC().instant();
        return JWT.create().withIssuer(EMISSOR).withSubject("1")
                .withIssuedAt(agora).withExpiresAt(agora.plus(Duration.ofHours(24))).sign(algoritmo);
    }

    public String validar(String token) {
        return verificador.verify(token).getSubject();
    }
}
