package br.senai.nexplm.usuario;

import br.senai.nexplm.common.ApiException;
import br.senai.nexplm.lambda.ValidacaoCadastroClient;
import br.senai.nexplm.registro.RegistroRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Regras de contas de usuário: login, cadastro, edição, senha e exclusão. */
@Service
public class UsuarioService {
    private final UsuarioRepository usuarios;
    private final RegistroRepository registros;
    private final ValidacaoCadastroClient lambda;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    public UsuarioService(UsuarioRepository usuarios, RegistroRepository registros, ValidacaoCadastroClient lambda) {
        this.usuarios = usuarios;
        this.registros = registros;
        this.lambda = lambda;
    }

    /** Dados recebidos do front para criar/editar uma conta. */
    public record DadosUsuario(String username, String name, String phone, String email,
                               String department, String profile, String password) {
        DadosUsuario normalizado() {
            return new DadosUsuario(
                    trim(username), trim(name), trim(phone),
                    email == null ? "" : email.trim().toLowerCase(),
                    trim(department), trim(profile), password);
        }

        private static String trim(String s) {
            return s == null ? "" : s.trim();
        }

        Map<String, Object> paraLambda() {
            Map<String, Object> m = new HashMap<>();
            m.put("username", username);
            m.put("name", name);
            m.put("phone", phone);
            m.put("email", email);
            m.put("department", department);
            m.put("profile", profile);
            if (password != null && !password.isEmpty()) m.put("password", password);
            return m;
        }
    }

    public Usuario login(String email, String senha) {
        String hash = usuarios.senhaHashPorEmail(email == null ? "" : email.trim()).orElse(null);
        if (hash == null || senha == null || !encoder.matches(senha, hash)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "E-mail ou senha incorretos. Confira os dados ou crie uma conta.");
        }
        return usuarios.buscarPorEmail(email.trim()).orElseThrow();
    }

    /** Cadastro feito pela tela "Criar conta" (qualquer pessoa). */
    @Transactional
    public Usuario registrar(DadosUsuario dados) {
        DadosUsuario d = dados.normalizado();
        if (d.profile().equals("ADM geral") || d.department().equals("Administrativo")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "O perfil ADM geral só pode ser criado pelo administrador.");
        }
        Usuario novo = criarConta(d);
        // Também cria a linha na tabela de usuários exibida no sistema (módulo "usuarios").
        Map<String, Object> registro = new LinkedHashMap<>();
        String id = UUID.randomUUID().toString();
        registro.put("id", id);
        registro.put("code", registros.proximoCodigoUsuario());
        registro.put("username", novo.username());
        registro.put("name", novo.name());
        registro.put("phone", novo.phone());
        registro.put("email", novo.email());
        registro.put("department", novo.department());
        registro.put("profile", novo.profile());
        registro.put("date", LocalDate.now().toString());
        registro.put("createdByEmail", novo.email());
        registros.inserir(id, "usuarios", registro);
        return novo;
    }

    /** Cadastro feito pelo ADM geral na página Usuários. */
    @Transactional
    public Usuario criarPeloAdm(DadosUsuario dados) {
        DadosUsuario d = dados.normalizado();
        if (d.profile().equals("ADM geral") && usuarios.existeAdmGeral(null)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Já existe um ADM geral cadastrado.");
        }
        return criarConta(d);
    }

    private Usuario criarConta(DadosUsuario d) {
        if (d.password() == null || d.password().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Informe uma senha.");
        }
        lambda.validar(d.paraLambda()); // <-- regra de negócio executada na AWS Lambda
        if (usuarios.existeEmailOuUsername(d.email(), d.username(), null)) {
            throw new ApiException(HttpStatus.CONFLICT, "Este e-mail ou nome de usuário já está cadastrado.");
        }
        long id = usuarios.inserir(d.username(), d.name(), d.phone(), d.email(),
                d.department(), d.profile(), encoder.encode(d.password()));
        return usuarios.buscarPorId(id).orElseThrow();
    }

    @Transactional
    public Usuario atualizar(long id, DadosUsuario dados) {
        Usuario atual = usuarios.buscarPorId(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Usuário não encontrado."));
        DadosUsuario d = dados.normalizado();
        if (d.profile().equals("ADM geral") && !"ADM geral".equals(atual.profile()) && usuarios.existeAdmGeral(id)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Já existe um ADM geral cadastrado.");
        }
        lambda.validar(d.paraLambda());
        if (usuarios.existeEmailOuUsername(d.email(), d.username(), id)) {
            throw new ApiException(HttpStatus.CONFLICT, "Este e-mail ou nome de usuário já está em uso por outra conta.");
        }
        usuarios.atualizar(id, d.username(), d.name(), d.phone(), d.email(), d.department(), d.profile());
        if (d.password() != null && !d.password().isEmpty()) {
            usuarios.atualizarSenha(id, encoder.encode(d.password()));
        }
        return usuarios.buscarPorId(id).orElseThrow();
    }

    @Transactional
    public void redefinirSenha(String email, String novaSenha) {
        Usuario u = usuarios.buscarPorEmail(email == null ? "" : email.trim())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Não encontramos uma conta com esse e-mail."));
        DadosUsuario d = new DadosUsuario(u.username(), u.name(), u.phone(), u.email(), u.department(), u.profile(), novaSenha);
        lambda.validar(d.paraLambda());
        usuarios.atualizarSenha(u.id(), encoder.encode(novaSenha));
    }

    public void excluir(long id) {
        Usuario u = usuarios.buscarPorId(id).orElse(null);
        if (u == null) return;
        if ("ADM geral".equals(u.profile())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "A conta do ADM geral não pode ser excluída.");
        }
        usuarios.excluir(id);
    }

    /** Cria o administrador padrão (admin@admin / 123admin) na primeira execução. */
    @Transactional
    public void garantirAdministrador() {
        if (usuarios.buscarPorEmail("admin@admin").isPresent()) return;
        long id = usuarios.inserir("admin", "Administrador", "", "admin@admin",
                "Administrativo", "ADM geral", encoder.encode("123admin"));
        Map<String, Object> registro = new LinkedHashMap<>();
        String regId = UUID.randomUUID().toString();
        registro.put("id", regId);
        registro.put("code", registros.proximoCodigoUsuario());
        registro.put("username", "admin");
        registro.put("name", "Administrador");
        registro.put("phone", "");
        registro.put("email", "admin@admin");
        registro.put("department", "Administrativo");
        registro.put("profile", "ADM geral");
        registro.put("date", LocalDate.now().toString());
        registro.put("createdByEmail", "admin@admin");
        registros.inserir(regId, "usuarios", registro);
    }
}
