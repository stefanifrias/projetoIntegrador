package br.senai.nexplm.lambda;

import br.senai.nexplm.common.ApiException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Chama a função AWS Lambda "plm-validar-cadastro" através do Amazon API Gateway.
 * A Lambda aplica as regras de negócio do cadastro de usuários e devolve
 * {"valido": true} ou {"valido": false, "erros": [...]}.
 */
@Component
public class ValidacaoCadastroClient {
    private static final Logger log = LoggerFactory.getLogger(ValidacaoCadastroClient.class);

    private final String url;
    private final ObjectMapper mapper;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public ValidacaoCadastroClient(@Value("${app.lambda.validacao-url}") String url, ObjectMapper mapper) {
        this.url = url == null ? "" : url.trim();
        this.mapper = mapper;
    }

    /** Lança ApiException(400) com as mensagens da Lambda se os dados forem inválidos. */
    public void validar(Map<String, Object> dados) {
        if (url.isEmpty()) {
            log.warn("LAMBDA_VALIDATION_URL não configurada: validação pela Lambda ignorada.");
            return;
        }
        try {
            String json = mapper.writeValueAsString(dados);
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json; charset=utf-8")
                    .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

            @SuppressWarnings("unchecked")
            Map<String, Object> body = mapper.readValue(response.body(), Map.class);
            if (response.statusCode() == 200 && Boolean.TRUE.equals(body.get("valido"))) {
                log.info("Lambda validou o cadastro de {}", dados.get("email"));
                return;
            }
            if (response.statusCode() == 400) {
                Object erros = body.get("erros");
                String mensagem = erros instanceof List<?> lista && !lista.isEmpty()
                        ? String.join(" ", lista.stream().map(String::valueOf).toList())
                        : "Dados de cadastro inválidos.";
                throw new ApiException(HttpStatus.BAD_REQUEST, mensagem);
            }
            log.error("Resposta inesperada da Lambda: HTTP {} - {}", response.statusCode(), response.body());
        } catch (ApiException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("Chamada à Lambda interrompida", e);
        } catch (Exception e) {
            log.error("Falha ao chamar a Lambda de validação", e);
        }
        throw new ApiException(HttpStatus.BAD_GATEWAY,
                "O serviço de validação (AWS Lambda) não respondeu. Tente novamente em instantes.");
    }
}
