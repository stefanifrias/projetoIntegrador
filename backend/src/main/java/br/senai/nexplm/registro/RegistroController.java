package br.senai.nexplm.registro;

import br.senai.nexplm.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * CRUD dos registros do fluxo PLM.
 *   GET    /api/registros            -> consulta (todos ou ?modulo=ideias)
 *   GET    /api/registros/{id}       -> consulta um registro
 *   POST   /api/registros            -> inserção
 *   PUT    /api/registros/{id}       -> atualização
 *   DELETE /api/registros/{id}       -> exclusão
 */
@RestController
@RequestMapping("/api/registros")
public class RegistroController {
    private static final Set<String> MODULOS = Set.of(
            "ideias", "projetos", "produtos", "receitas", "testes", "compras",
            "marketing", "aprovacoes", "liberacoes", "usuarios", "lixeira");

    private final RegistroRepository repo;

    public RegistroController(RegistroRepository repo) {
        this.repo = repo;
    }

    /** Corpo das requisições POST/PUT: {"id": "...", "modulo": "ideias", "dados": {...}} */
    public record RegistroRequest(String id, String modulo, Map<String, Object> dados) {
    }

    @GetMapping
    public List<Map<String, Object>> listar(@RequestParam(required = false) String modulo) {
        return repo.listar(modulo);
    }

    @GetMapping("/{id}")
    public Map<String, Object> buscar(@PathVariable String id) {
        return repo.buscar(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Registro não encontrado."));
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> criar(@RequestBody RegistroRequest req) {
        validar(req.id(), req);
        if (repo.existe(req.id())) {
            // O front pode reenviar o mesmo registro; nesse caso apenas atualiza.
            repo.atualizar(req.id(), req.modulo(), req.dados());
        } else {
            repo.inserir(req.id(), req.modulo(), req.dados());
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", req.id()));
    }

    @PutMapping("/{id}")
    public Map<String, Object> atualizar(@PathVariable String id, @RequestBody RegistroRequest req) {
        validar(id, req);
        if (repo.atualizar(id, req.modulo(), req.dados()) == 0) {
            repo.inserir(id, req.modulo(), req.dados());
        }
        return Map.of("id", id);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@PathVariable String id) {
        repo.excluir(id);
        return ResponseEntity.noContent().build();
    }

    private void validar(String id, RegistroRequest req) {
        if (id == null || id.isBlank() || id.length() > 64) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Identificador do registro inválido.");
        }
        if (req.modulo() == null || !MODULOS.contains(req.modulo())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Módulo inválido.");
        }
        if (req.dados() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Dados do registro não informados.");
        }
        req.dados().put("id", id);
    }
}
