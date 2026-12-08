package br.senai.nexplm.usuario;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Login, "Criar conta" e "Esqueci minha senha" da tela inicial. */
@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final UsuarioService service;

    public AuthController(UsuarioService service) {
        this.service = service;
    }

    public record LoginRequest(String email, String password) {
    }

    @PostMapping("/login")
    public Usuario login(@RequestBody LoginRequest req) {
        return service.login(req.email(), req.password());
    }

    @PostMapping("/registrar")
    @ResponseStatus(HttpStatus.CREATED)
    public Usuario registrar(@RequestBody UsuarioService.DadosUsuario dados) {
        return service.registrar(dados);
    }

    @PostMapping("/redefinir-senha")
    public Map<String, String> redefinirSenha(@RequestBody LoginRequest req) {
        service.redefinirSenha(req.email(), req.password());
        return Map.of("message", "Senha atualizada.");
    }
}
