package dev.azbito.razao.platform.secrets;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Cifra o que não pode ficar legível no banco: certificado A1, senha dele e credencial da Receita.
 * AES-256-GCM com a chave de {@code RAZAO_SECRETS_KEY} (32 bytes em Base64). Quem levar só o banco,
 * ou só um backup dele, não consegue assinar nota em nome de ninguém.
 * <p>
 * O {@code context} entra na autenticação: um valor copiado para a linha de outra empresa não abre.
 */
@Component
public class SecretBox {

    private static final Logger log = LoggerFactory.getLogger(SecretBox.class);
    /** Chave pública de desenvolvimento. Serve para rodar na máquina de quem programa e só. */
    static final String DEVELOPMENT_KEY = "cmF6YW8tY2hhdmUtZGUtZGVzZW52b2x2aW1lbnRvLTE=";
    private static final byte FORMAT = 1;
    private static final int IV = 12;
    private static final int TAG_BITS = 128;

    private final SecretKeySpec key;
    private final boolean development;
    private final SecureRandom random = new SecureRandom();

    public SecretBox(@Value("${razao.secrets.key:}") String configured) {
        String key = configured.isBlank() ? DEVELOPMENT_KEY : configured;
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(key.strip());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("RAZAO_SECRETS_KEY não está em Base64", e);
        }
        if (bytes.length != 32) {
            throw new IllegalStateException("RAZAO_SECRETS_KEY precisa ter 32 bytes em Base64 (openssl rand -base64 32); veio com "
                + bytes.length);
        }
        this.key = new SecretKeySpec(bytes, "AES");
        this.development = DEVELOPMENT_KEY.equals(key.strip());
        if (development) {
            log.warn("Segredos cifrados com a chave de desenvolvimento. Defina RAZAO_SECRETS_KEY antes de guardar certificado de verdade.");
        }
    }

    /** Quem fala com um serviço de verdade chama isto ao iniciar: a chave de desenvolvimento está no repositório. */
    public void requireRealKey(String reason) {
        if (development) {
            throw new IllegalStateException(reason + " exige RAZAO_SECRETS_KEY própria (openssl rand -base64 32)");
        }
    }

    public byte[] seal(byte[] plain, String context) {
        byte[] iv = new byte[IV];
        random.nextBytes(iv);
        try {
            byte[] sealed = cipher(Cipher.ENCRYPT_MODE, iv, context).doFinal(plain);
            return ByteBuffer.allocate(1 + IV + sealed.length).put(FORMAT).put(iv).put(sealed).array();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Falha ao cifrar", e);
        }
    }

    public byte[] open(byte[] sealed, String context) {
        if (sealed.length <= 1 + IV || sealed[0] != FORMAT) {
            throw new IllegalStateException("Segredo em formato desconhecido");
        }
        try {
            return cipher(Cipher.DECRYPT_MODE, Arrays.copyOfRange(sealed, 1, 1 + IV), context)
                .doFinal(sealed, 1 + IV, sealed.length - 1 - IV);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Não foi possível abrir o segredo: a RAZAO_SECRETS_KEY mudou ou o valor foi alterado", e);
        }
    }

    public byte[] seal(String plain, String context) {
        return seal(plain.getBytes(StandardCharsets.UTF_8), context);
    }

    public String openText(byte[] sealed, String context) {
        return new String(open(sealed, context), StandardCharsets.UTF_8);
    }

    private Cipher cipher(int mode, byte[] iv, String context) throws GeneralSecurityException {
        var cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, iv));
        cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
        return cipher;
    }
}
