package com.englishteacherhub.api;

import com.englishteacherhub.api.domain.agenda.*;
import com.englishteacherhub.api.domain.aluno.*;
import com.englishteacherhub.api.domain.professor.*;
import java.util.List;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;

class MapeamentoTest {
    @Test void compilaConsultasDeclaradasSemConexao() {
        var cfg = new Configuration()
                .setProperty("hibernate.boot.allow_jdbc_metadata_access", "false")
                .setProperty("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect");
        for (var tipo : List.of(Professor.class, Agenda.class, Aluno.class, EvolucaoNivel.class,
                Grade.class, Faixa.class, Recorrencia.class, Sessao.class, Planejamento.class, Registro.class))
            cfg.addAnnotatedClass(tipo);
        try (var factory = cfg.buildSessionFactory(); var session = factory.openSession()) {
            var repositorios = new JpaRepositoryFactory(session);
            repositorios.getRepository(ProfessorRepository.class);
            repositorios.getRepository(AlunoRepository.class);
            repositorios.getRepository(EvolucaoNivelRepository.class);
        }
    }
}
