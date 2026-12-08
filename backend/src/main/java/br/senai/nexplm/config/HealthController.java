package br.senai.nexplm.config;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/** GET /api/health -> confirma que o backend está no ar e conectado ao RDS. */
@RestController
public class HealthController {
    private final JdbcTemplate jdbc;

    public HealthController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/health")
    public Map<String, Object> health() {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("backend", "ok");
        try {
            r.put("banco", "ok - MySQL " + jdbc.queryForObject("SELECT VERSION()", String.class));
            r.put("usuarios", jdbc.queryForObject("SELECT COUNT(*) FROM usuarios", Integer.class));
            r.put("registros", jdbc.queryForObject("SELECT COUNT(*) FROM registros", Integer.class));
        } catch (Exception e) {
            r.put("banco", "erro: " + e.getMessage());
        }
        return r;
    }
}
