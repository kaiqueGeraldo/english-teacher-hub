package com.englishteacherhub.api;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.englishteacherhub.api.infra.security.JwtService;
import com.englishteacherhub.api.domain.professor.Papel;
import java.util.UUID;
import java.time.Instant;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {
    private final UUID id = UUID.randomUUID();
    private final String segredo = "teste".repeat(8);
    private final JwtService jwt = new JwtService(segredo);

    @Test
    void emiteSomenteParaProfessorComValidadeDeUmDia() {
        var token = jwt.emitir(id, Papel.PROFESSOR);
        var dados = JWT.decode(token);
        assertEquals("HS256", dados.getAlgorithm());
        assertEquals(id, jwt.validar(token).id());
        assertEquals(Papel.PROFESSOR, jwt.validar(token).papel());
        assertEquals(dados.getIssuedAtAsInstant().plusSeconds(86400), dados.getExpiresAtAsInstant());
    }

    @Test
    void rejeitaAssinaturaInvalidaTokenExpiradoEChaveCurta() {
        var outro = new JwtService("x".repeat(32));
        String expirado = JWT.create().withIssuer("english-teacher-hub").withSubject(id.toString()).withClaim("papel", "PROFESSOR")
                .withExpiresAt(Instant.EPOCH).sign(Algorithm.HMAC256(segredo));
        assertThrows(JWTVerificationException.class, () -> jwt.validar(outro.emitir(id, Papel.PROFESSOR)));
        assertThrows(JWTVerificationException.class, () -> jwt.validar(expirado));
        assertThrows(IllegalStateException.class, () -> new JwtService("curta"));
    }
}
