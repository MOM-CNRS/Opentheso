package fr.cnrs.opentheso.shared.crypto;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Empreinte d'une clé API (HMAC-SHA256 avec {@code crypto.key}), rangée dans {@code users.apikey_hash}.
 * <p>
 * Le chiffrement AES-GCM des clés est aléatoire (un IV par chiffrement) : on ne peut pas chercher une clé
 * chiffrée par égalité. L'empreinte, elle, est stable et indexée, ce qui évite de déchiffrer toutes les clés
 * à chaque appel. Étant calculée avec la clé secrète du serveur, elle ne permet pas de retrouver les clés
 * à partir de la base seule.
 */
@Component
public class ApiKeyFingerprint {

    private static final String ALGORITHM = "HmacSHA256";

    private final byte[] secret;

    public ApiKeyFingerprint(@Value("${crypto.key}") String cryptoKey) {
        try {
            // Dérivée de crypto.key, mais distincte de la clé de chiffrement
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            sha.update("opentheso-apikey-fingerprint:".getBytes(StandardCharsets.UTF_8));
            this.secret = sha.digest(cryptoKey.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }

    /** 64 caractères hexadécimaux. */
    public String of(String plainKey) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(secret, ALGORITHM));
            return HexFormat.of().formatHex(mac.doFinal(plainKey.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Impossible de calculer l'empreinte de la clé API", e);
        }
    }
}
