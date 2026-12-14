package br.com.loja.erp.common;

import java.util.regex.Pattern;

public final class Idempotency {

    public static final String HEADER = "Idempotency-Key";
    private static final Pattern VALID = Pattern.compile("^[A-Za-z0-9-]{16,64}$");

    private Idempotency() {}

    public static String require(String key) {
        if (key == null || !VALID.matcher(key).matches()) {
            throw BusinessException.badRequest("IDEMPOTENCY_KEY_INVALIDA",
                    "Cabecalho Idempotency-Key obrigatorio (16 a 64 caracteres alfanumericos ou hifen).");
        }
        return key;
    }
}
