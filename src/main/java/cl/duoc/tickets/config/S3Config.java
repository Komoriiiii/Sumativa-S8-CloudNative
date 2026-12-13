package cl.duoc.tickets.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

/**
 * Las credenciales se resuelven con la cadena por defecto del SDK:
 *  - Local: variables AWS_ACCESS_KEY_ID / AWS_SECRET_ACCESS_KEY / AWS_SESSION_TOKEN (AWS Academy -> AWS Details)
 *  - EC2: Instance Profile (LabInstanceProfile), sin configurar nada.
 */
@Configuration
public class S3Config {

    @Bean
    S3Client s3Client(@Value("${app.aws.region}") String region) {
        return S3Client.builder().region(Region.of(region)).build();
    }
}
