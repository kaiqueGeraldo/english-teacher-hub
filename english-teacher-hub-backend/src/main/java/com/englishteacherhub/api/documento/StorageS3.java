package com.englishteacherhub.api.documento;

import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.*;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.*;

@Component
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "s3")
class StorageS3 implements DocumentoStorage, AutoCloseable {
    private final S3Client cliente;
    private final String bucket;

    StorageS3(@Value("${app.storage.s3.endpoint}") URI endpoint,
              @Value("${app.storage.s3.bucket}") String bucket,
              @Value("${app.storage.s3.region}") String region,
              @Value("${app.storage.s3.access-key}") String access,
              @Value("${app.storage.s3.secret-key}") String secret) {
        if (!"https".equals(endpoint.getScheme()) || bucket.isBlank() || access.isBlank() || secret.isBlank())
            throw new IllegalArgumentException("Configuração S3 incompleta ou sem HTTPS");
        this.bucket = bucket;
        cliente = S3Client.builder()
                .httpClientBuilder(UrlConnectionHttpClient.builder().connectionTimeout(Duration.ofSeconds(3))
                        .socketTimeout(Duration.ofSeconds(8)))
                .overrideConfiguration(c -> c.apiCallTimeout(Duration.ofSeconds(10)))
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(access, secret)))
                .endpointOverride(endpoint).region(Region.of(region))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true)
                        .chunkedEncodingEnabled(false).build())
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
                .build();
    }

    public void salvar(String chave, InputStream dados, long tamanho, String tipo) {
        cliente.putObject(r -> r.bucket(bucket).key(chave).contentType(tipo), RequestBody.fromInputStream(dados, tamanho));
    }

    public InputStream abrir(String chave) {
        return cliente.getObject(r -> r.bucket(bucket).key(chave));
    }

    public void excluir(String chave) {
        cliente.deleteObject(r -> r.bucket(bucket).key(chave));
    }

    public void close() { cliente.close(); }
}
