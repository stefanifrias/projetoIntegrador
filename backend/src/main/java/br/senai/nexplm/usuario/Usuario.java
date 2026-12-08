package br.senai.nexplm.usuario;

/**
 * Conta de usuário devolvida para o front (sem a senha).
 * Os nomes dos campos são os mesmos que o script.js já usava.
 */
public record Usuario(
        Long id,
        String username,
        String name,
        String phone,
        String email,
        String department,
        String profile,
        String createdAt
) {
}
