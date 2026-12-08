package br.senai.nexplm.usuario;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** CRUD da tabela "usuarios" no RDS MySQL. */
@Repository
public class UsuarioRepository {
    private final JdbcTemplate jdbc;

    private static final RowMapper<Usuario> MAPPER = (rs, i) -> new Usuario(
            rs.getLong("id"),
            rs.getString("username"),
            rs.getString("nome"),
            rs.getString("telefone"),
            rs.getString("email"),
            rs.getString("departamento"),
            rs.getString("perfil"),
            rs.getDate("criado_em").toLocalDate().toString()
    );

    public UsuarioRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ---------- SELECT ----------
    public List<Usuario> listar() {
        return jdbc.query("SELECT * FROM usuarios ORDER BY id", MAPPER);
    }

    public Optional<Usuario> buscarPorId(long id) {
        return jdbc.query("SELECT * FROM usuarios WHERE id = ?", MAPPER, id).stream().findFirst();
    }

    public Optional<Usuario> buscarPorEmail(String email) {
        return jdbc.query("SELECT * FROM usuarios WHERE LOWER(email) = LOWER(?)", MAPPER, email).stream().findFirst();
    }

    public Optional<String> senhaHashPorEmail(String email) {
        return jdbc.queryForList("SELECT senha_hash FROM usuarios WHERE LOWER(email) = LOWER(?)", String.class, email)
                .stream().findFirst();
    }

    /** Existe outra conta (diferente de ignorarId) com este e-mail ou nome de usuário? */
    public boolean existeEmailOuUsername(String email, String username, Long ignorarId) {
        Integer total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM usuarios WHERE (LOWER(email) = LOWER(?) OR LOWER(username) = LOWER(?)) AND id <> ?",
                Integer.class, email, username, ignorarId == null ? -1L : ignorarId);
        return total != null && total > 0;
    }

    public boolean existeAdmGeral(Long ignorarId) {
        Integer total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM usuarios WHERE perfil = 'ADM geral' AND id <> ?",
                Integer.class, ignorarId == null ? -1L : ignorarId);
        return total != null && total > 0;
    }

    // ---------- INSERT ----------
    public long inserir(String username, String nome, String telefone, String email,
                        String departamento, String perfil, String senhaHash) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO usuarios (username, nome, telefone, email, departamento, perfil, senha_hash, criado_em) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, username);
            ps.setString(2, nome);
            ps.setString(3, telefone);
            ps.setString(4, email);
            ps.setString(5, departamento);
            ps.setString(6, perfil);
            ps.setString(7, senhaHash);
            ps.setObject(8, LocalDate.now());
            return ps;
        }, keys);
        return keys.getKey().longValue();
    }

    // ---------- UPDATE ----------
    public void atualizar(long id, String username, String nome, String telefone, String email,
                          String departamento, String perfil) {
        jdbc.update("UPDATE usuarios SET username = ?, nome = ?, telefone = ?, email = ?, departamento = ?, perfil = ? WHERE id = ?",
                username, nome, telefone, email, departamento, perfil, id);
    }

    public void atualizarSenha(long id, String senhaHash) {
        jdbc.update("UPDATE usuarios SET senha_hash = ? WHERE id = ?", senhaHash, id);
    }

    // ---------- DELETE ----------
    public int excluir(long id) {
        return jdbc.update("DELETE FROM usuarios WHERE id = ?", id);
    }
}
