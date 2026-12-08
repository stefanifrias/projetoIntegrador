package br.senai.nexplm.usuario;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * CRUD das contas de usuário.
 *   GET    /api/usuarios        -> consulta
 *   POST   /api/usuarios        -> inserção (ADM geral cadastrando funcionário)
 *   PUT    /api/usuarios/{id}   -> atualização (perfil, departamento, dados pessoais, senha)
 *   DELETE /api/usuarios/{id}   -> exclusão (desligar funcionário)
 */
@RestController
@RequestMapping("/api/usuarios")
public class UsuarioController {
    private final UsuarioService service;
    private final UsuarioRepository repo;

    public UsuarioController(UsuarioService service, UsuarioRepository repo) {
        this.service = service;
        this.repo = repo;
    }

    @GetMapping
    public List<Usuario> listar() {
        return repo.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Usuario criar(@RequestBody UsuarioService.DadosUsuario dados) {
        return service.criarPeloAdm(dados);
    }

    @PutMapping("/{id}")
    public Usuario atualizar(@PathVariable long id, @RequestBody UsuarioService.DadosUsuario dados) {
        return service.atualizar(id, dados);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@PathVariable long id) {
        service.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
