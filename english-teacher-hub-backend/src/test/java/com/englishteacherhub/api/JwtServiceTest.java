package com.englishteacherhub.api;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.englishteacherhub.api.infra.security.JwtService;
import java.time.Instant;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {
    private final String segredo = "teste".repeat(8);
    private final JwtService jwt = new JwtService(segredo);

    @Test
    void emiteSomenteParaProfessorComValidadeDeUmDia() {
        var token = jwt.emitir();
        var dados = JWT.decode(token);
        assertEquals("HS256", dados.getAlgorithm());
        assertEquals("1", jwt.validar(token));
        assertEquals(dados.getIssuedAtAsInstant().plusSeconds(86400), dados.getExpiresAtAsInstant());
    }

    @Test
    void rejeitaAssinaturaInvalidaTokenExpiradoEChaveCurta() {
        var outro = new JwtService("x".repeat(32));
        String expirado = JWT.create().withIssuer("english-teacher-hub").withSubject("1")
                .withExpiresAt(Instant.now().minusSeconds(60)).sign(Algorithm.HMAC256(segredo));
        assertThrows(JWTVerificationException.class, () -> jwt.validar(outro.emitir()));
        assertThrows(JWTVerificationException.class, () -> jwt.validar(expirado));
        assertThrows(IllegalStateException.class, () -> new JwtService("curta"));
    }
}
