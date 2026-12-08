package br.senai.nexplm.registro;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** CRUD da tabela "registros" no RDS MySQL. */
@Repository
public class RegistroRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public RegistroRepository(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    private final RowMapper<Map<String, Object>> rowMapper = (rs, i) -> {
        Map<String, Object> linha = new LinkedHashMap<>();
        linha.put("id", rs.getString("id"));
        linha.put("modulo", rs.getString("modulo"));
        try {
            linha.put("dados", mapper.readValue(rs.getString("dados"), Map.class));
        } catch (JsonProcessingException e) {
            linha.put("dados", Map.of("id", rs.getString("id")));
        }
        return linha;
    };

    // ---------- SELECT ----------
    public List<Map<String, Object>> listar(String modulo) {
        if (modulo == null || modulo.isBlank()) {
            return jdbc.query("SELECT id, modulo, dados FROM registros ORDER BY criado_em, id", rowMapper);
        }
        return jdbc.query("SELECT id, modulo, dados FROM registros WHERE modulo = ? ORDER BY criado_em, id", rowMapper, modulo);
    }

    public Optional<Map<String, Object>> buscar(String id) {
        return jdbc.query("SELECT id, modulo, dados FROM registros WHERE id = ?", rowMapper, id).stream().findFirst();
    }

    public boolean existe(String id) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM registros WHERE id = ?", Integer.class, id);
        return total != null && total > 0;
    }

    /** Próximo código USR-001, USR-002... para a tabela de usuários do sistema. */
    public String proximoCodigoUsuario() {
        Integer maior = jdbc.queryForObject(
                "SELECT COALESCE(MAX(CAST(SUBSTRING_INDEX(codigo, '-', -1) AS UNSIGNED)), 0) FROM registros WHERE modulo = 'usuarios'",
                Integer.class);
        return String.format("USR-%03d", (maior == null ? 0 : maior) + 1);
    }

    // ---------- INSERT ----------
    public void inserir(String id, String modulo, Map<String, Object> dados) {
        jdbc.update("INSERT INTO registros (id, modulo, codigo, status, status_aprovacao, departamento, criado_por_email, data_criacao, dados) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, modulo, texto(dados, "code", 30), texto(dados, "status", 60), texto(dados, "approvalStatus", 60),
                texto(dados, "department", 30), texto(dados, "createdByEmail", 150), texto(dados, "date", 10), json(dados));
    }

    // ---------- UPDATE ----------
    public int atualizar(String id, String modulo, Map<String, Object> dados) {
        return jdbc.update("UPDATE registros SET modulo = ?, codigo = ?, status = ?, status_aprovacao = ?, departamento = ?, " +
                        "criado_por_email = ?, data_criacao = ?, dados = ? WHERE id = ?",
                modulo, texto(dados, "code", 30), texto(dados, "status", 60), texto(dados, "approvalStatus", 60),
                texto(dados, "department", 30), texto(dados, "createdByEmail", 150), texto(dados, "date", 10), json(dados), id);
    }

    // ---------- DELETE ----------
    public int excluir(String id) {
        return jdbc.update("DELETE FROM registros WHERE id = ?", id);
    }

    private String json(Map<String, Object> dados) {
        try {
            return mapper.writeValueAsString(dados);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Dados inválidos", e);
        }
    }

    /** Copia um campo do JSON para a coluna, respeitando o tamanho da coluna. */
    private static String texto(Map<String, Object> dados, String campo, int tamanhoMaximo) {
        Object valor = dados.get(campo);
        if (valor == null) return null;
        String s = String.valueOf(valor);
        return s.length() > tamanhoMaximo ? s.substring(0, tamanhoMaximo) : s;
    }
}
