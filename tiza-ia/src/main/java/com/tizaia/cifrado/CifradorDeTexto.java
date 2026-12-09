package com.tizaia.cifrado;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.encrypt.Encryptors;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.stereotype.Component;

/**
 * Cifrado en reposo del contenido sensible (RF-14, RF-15, RNF-04) con rotación de claves.
 *
 * <p>Usa {@link Encryptors#delux} de Spring Security Crypto (AES-256 en modo GCM, vector de inicialización
 * aleatorio por valor, clave derivada con PBKDF2): no hay criptografía propia. La clave vigente llega por
 * {@code TIZA_CLAVE_CIFRADO}; las claves retiradas, por {@code TIZA_CLAVES_ANTERIORES} (separadas por comas), para
 * poder leer lo que se cifró con ellas. Sin clave vigente el contenido se guarda en claro y se avisa en el registro.
 *
 * <p>Formato guardado: {@code enc2:<id de clave>:<texto cifrado>}. El id son 8 caracteres hexadecimales de un
 * resumen SHA-256 de la clave: sirve para elegir la clave correcta y no permite recuperarla (la clave exige 32
 * caracteres o más). Se siguen leyendo los valores {@code enc1:} (sin id, de la primera versión) y los que no
 * tienen prefijo (guardados antes de activar el cifrado).
 *
 * <p>Alcance honesto: protege los datos guardados en la base (copias de seguridad, acceso directo al
 * almacenamiento). No es cifrado extremo a extremo: el servidor descifra para armar el contexto y consultar la IA.
 */
@Component
public class CifradorDeTexto {
    static final String PREFIJO_ACTUAL = "enc2:";
    static final String PREFIJO_INICIAL = "enc1:";
    private static final int LONGITUD_MINIMA_CLAVE = 32;
    private static final Logger registro = LoggerFactory.getLogger(CifradorDeTexto.class);

    private final Map<String, TextEncryptor> cifradores = new LinkedHashMap<>();
    private final String idVigente;

    @Autowired
    public CifradorDeTexto(@Value("${tiza.cifrado.clave:}") String clave,
                           @Value("${tiza.cifrado.sal}") String sal,
                           @Value("${tiza.cifrado.claves-anteriores:}") String clavesAnteriores) {
        if (clave == null || clave.isBlank()) {
            registro.warn("TIZA_CLAVE_CIFRADO no está definida: el contenido se guarda SIN cifrar.");
            this.idVigente = null;
        } else {
            this.idVigente = registrar(clave, sal);
        }
        if (clavesAnteriores != null) {
            for (String anterior : clavesAnteriores.split(",")) {
                if (!anterior.isBlank()) {
                    registrar(anterior.strip(), sal);
                }
            }
        }
    }

    public CifradorDeTexto(String clave, String sal) {
        this(clave, sal, "");
    }

    private String registrar(String clave, String sal) {
        if (clave.length() < LONGITUD_MINIMA_CLAVE) {
            throw new IllegalStateException(
                    "Las claves de cifrado deben tener al menos " + LONGITUD_MINIMA_CLAVE + " caracteres.");
        }
        String id = identificador(clave);
        cifradores.putIfAbsent(id, Encryptors.delux(clave, sal));
        return id;
    }

    static String identificador(String clave) {
        try {
            byte[] resumen = MessageDigest.getInstance("SHA-256").digest(clave.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(resumen, 0, 4);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public boolean activo() {
        return idVigente != null;
    }

    public String prefijoVigente() {
        return idVigente == null ? "" : PREFIJO_ACTUAL + idVigente + ":";
    }

    public String cifrar(String texto) {
        if (texto == null || idVigente == null) {
            return texto;
        }
        return prefijoVigente() + cifradores.get(idVigente).encrypt(texto);
    }

    public String descifrar(String guardado) {
        if (guardado == null) {
            return null;
        }
        if (guardado.startsWith(PREFIJO_ACTUAL)) {
            String resto = guardado.substring(PREFIJO_ACTUAL.length());
            int corte = resto.indexOf(':');
            if (corte < 0) {
                throw new IllegalStateException("Contenido cifrado con formato inválido.");
            }
            TextEncryptor cifrador = cifradores.get(resto.substring(0, corte));
            if (cifrador == null) {
                throw new IllegalStateException("Hay contenido cifrado con una clave que no está configurada ("
                        + resto.substring(0, corte) + "). Agrégala a TIZA_CLAVES_ANTERIORES.");
            }
            return cifrador.decrypt(resto.substring(corte + 1));
        }
        if (guardado.startsWith(PREFIJO_INICIAL)) {
            return descifrarSinId(guardado.substring(PREFIJO_INICIAL.length()));
        }
        return guardado;
    }

    private String descifrarSinId(String cifrado) {
        if (cifradores.isEmpty()) {
            throw new IllegalStateException("Hay contenido cifrado pero TIZA_CLAVE_CIFRADO no está definida.");
        }
        RuntimeException ultimo = null;
        for (TextEncryptor cifrador : cifradores.values()) {
            try {
                return cifrador.decrypt(cifrado);
            } catch (RuntimeException e) {
                ultimo = e;
            }
        }
        throw ultimo;
    }
}
