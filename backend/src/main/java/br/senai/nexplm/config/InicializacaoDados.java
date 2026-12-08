package br.senai.nexplm.config;

import br.senai.nexplm.usuario.UsuarioService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/** Ao iniciar, garante que exista o login admin@admin / 123admin. */
@Component
public class InicializacaoDados implements CommandLineRunner {
    private final UsuarioService service;

    public InicializacaoDados(UsuarioService service) {
        this.service = service;
    }

    @Override
    public void run(String... args) {
        service.garantirAdministrador();
    }
}
