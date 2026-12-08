package br.senai.nexplm.arquivo;

import br.senai.nexplm.common.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Imagens e arquivos do site ficam no Amazon S3, não na EC2.
 *   GET  /api/assets              -> lista os arquivos do bucket (s3:ListBucket)
 *   GET  /api/assets/{caminho}    -> redireciona para o arquivo no S3 com URL temporária (s3:GetObject)
 *   POST /api/arquivos            -> envia anexos das receitas para o bucket (s3:PutObject em receitas/*)
 * As permissões vêm da IAM Role da instância EC2: não há chave de acesso no código.
 */
@RestController
public class ArquivoController {
    private static final Logger log = LoggerFactory.getLogger(ArquivoController.class);
    private static final String PREFIXO_ASSETS = "/api/assets/";

    private final S3Client s3;
    private final S3Presigner presigner;
    private final String bucket;

    public ArquivoController(S3Client s3, S3Presigner presigner, @Value("${app.s3.bucket}") String bucket) {
        this.s3 = s3;
        this.presigner = presigner;
        this.bucket = bucket == null ? "" : bucket.trim();
    }

    @GetMapping("/api/assets")
    public List<Map<String, Object>> listar() {
        exigirBucket();
        try {
            return s3.listObjectsV2(ListObjectsV2Request.builder().bucket(bucket).build())
                    .contents().stream()
                    .map(o -> Map.<String, Object>of(
                            "chave", o.key(),
                            "tamanhoBytes", o.size(),
                            "url", PREFIXO_ASSETS + o.key()))
                    .toList();
        } catch (S3Exception e) {
            log.error("Erro ao listar o bucket {}", bucket, e);
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Não foi possível listar o bucket S3: " + e.awsErrorDetails().errorMessage());
        }
    }

    @GetMapping("/api/assets/**")
    public ResponseEntity<Void> abrir(HttpServletRequest request) {
        exigirBucket();
        String chave = URLDecoder.decode(
                request.getRequestURI().substring(request.getRequestURI().indexOf(PREFIXO_ASSETS) + PREFIXO_ASSETS.length()),
                StandardCharsets.UTF_8);
        if (chave.isBlank() || chave.contains("..")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Arquivo inválido.");
        }
        URI url = URI.create(presigner.presignGetObject(p -> p
                .signatureDuration(Duration.ofMinutes(15))
                .getObjectRequest(g -> g.bucket(bucket).key(chave))
        ).url().toString());
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, url.toString())
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=600")
                .build();
    }

    @PostMapping("/api/arquivos")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> enviar(@RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        exigirBucket();
        if (arquivo.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Arquivo vazio.");
        }
        String chave = "receitas/" + UUID.randomUUID() + "-" + nomeSeguro(arquivo.getOriginalFilename());
        try {
            s3.putObject(PutObjectRequest.builder()
                            .bucket(bucket)
                            .key(chave)
                            .contentType(arquivo.getContentType() == null ? "application/octet-stream" : arquivo.getContentType())
                            .build(),
                    RequestBody.fromInputStream(arquivo.getInputStream(), arquivo.getSize()));
        } catch (S3Exception e) {
            log.error("Erro ao enviar {} para o S3", chave, e);
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Não foi possível enviar o arquivo ao S3: " + e.awsErrorDetails().errorMessage());
        }
        return Map.of("key", chave, "url", PREFIXO_ASSETS + chave);
    }

    private void exigirBucket() {
        if (bucket.isEmpty()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Bucket S3 não configurado (variável S3_BUCKET).");
        }
    }

    /** Remove acentos e caracteres especiais do nome do arquivo. */
    private static String nomeSeguro(String nome) {
        String base = nome == null || nome.isBlank() ? "arquivo" : nome;
        base = Normalizer.normalize(base, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        base = base.replaceAll("[^A-Za-z0-9._-]", "_");
        return base.length() > 80 ? base.substring(base.length() - 80) : base;
    }
}
