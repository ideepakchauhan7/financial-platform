package com.fintech.platform.security;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;

import org.springframework.beans.factory.annotation.Value;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

@Configuration
public class JwtConfig {

        public static final String ISSUER = "financial-platform";
        public static final String AUDIENCE = "financial-api";
        public static final long ACCESS_SECONDS = 900;

        @Bean
        RSAPublicKey jwtPublicKey(
                        @Value("${app.jwt.public-key}") String pem) {
                try {
                        byte[] der = decodePem(pem);
                        return (RSAPublicKey) KeyFactory.getInstance("RSA")
                                        .generatePublic(new X509EncodedKeySpec(der));
                } catch (GeneralSecurityException ex) {
                        throw new IllegalStateException(
                                        "Could not read RSA public key", ex);
                }
        }

        @Bean
        RSAPrivateKey jwtPrivateKey(
                        @Value("${app.jwt.private-key}") String pem) {
                try {
                        byte[] der = decodePem(pem);
                        return (RSAPrivateKey) KeyFactory.getInstance("RSA")
                                        .generatePrivate(new PKCS8EncodedKeySpec(der));
                } catch (GeneralSecurityException ex) {
                        throw new IllegalStateException(
                                        "Could not read PKCS#8 RSA private key", ex);
                }
        }

        @Bean
        @Profile("!keycloak")
        JwtDecoder jwtDecoder(RSAPublicKey publicKey) {
                NimbusJwtDecoder decoder = NimbusJwtDecoder
                                .withPublicKey(publicKey)
                                .signatureAlgorithm(SignatureAlgorithm.RS256)
                                .build();

                decoder.setJwtValidator(
                                JwtValidators.createDefaultWithIssuer("financial-platform"));

                return decoder;
        }

        @Bean
        JwtEncoder jwtEncoder(
                        RSAPublicKey publicKey,
                        RSAPrivateKey privateKey) {
                RSAKey rsaKey = new RSAKey.Builder(publicKey)
                                .privateKey(privateKey)
                                .build();

                JWKSource<SecurityContext> source = new ImmutableJWKSet<>(new JWKSet(rsaKey));

                return new NimbusJwtEncoder(source);
        }

        @Bean
        JwtAuthenticationConverter jwtAuthenticationConverter() {
                JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();

                authorities.setAuthoritiesClaimName("roles");
                authorities.setAuthorityPrefix("");

                JwtAuthenticationConverter converter = new JwtAuthenticationConverter();

                converter.setJwtGrantedAuthoritiesConverter(authorities);
                return converter;
        }

        private static byte[] decodePem(String pem) {
                String body = pem
                                .replaceAll("-----BEGIN [^-]+-----", "")
                                .replaceAll("-----END [^-]+-----", "")
                                .replaceAll("\\s", "");

                return Base64.getDecoder().decode(body);
        }
}