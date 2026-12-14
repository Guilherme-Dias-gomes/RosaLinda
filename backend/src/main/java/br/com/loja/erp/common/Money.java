package br.com.loja.erp.common;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/** Regras monetarias centralizadas. Nunca usar float/double para dinheiro. */
public final class Money {

    public static final int SCALE = 2;
    public static final RoundingMode ROUNDING = RoundingMode.HALF_EVEN;

    private Money() {}

    public static BigDecimal of(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(SCALE, ROUNDING);
    }

    public static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(SCALE);
    }

    public static boolean isPositive(BigDecimal v) {
        return v != null && v.signum() > 0;
    }

    /** Verifica se o valor ja esta em centavos (no maximo 2 casas decimais). */
    public static boolean hasValidScale(BigDecimal v) {
        return v != null && v.stripTrailingZeros().scale() <= SCALE;
    }

    /**
     * Divide um valor em N parcelas em centavos. As primeiras recebem o valor arredondado
     * para baixo; a ultima absorve a diferenca, garantindo soma exata.
     */
    public static List<BigDecimal> split(BigDecimal total, int parts) {
        if (parts < 1) {
            throw new IllegalArgumentException("parts deve ser >= 1");
        }
        BigDecimal t = of(total);
        BigDecimal base = t.divide(BigDecimal.valueOf(parts), SCALE, RoundingMode.DOWN);
        List<BigDecimal> result = new ArrayList<>(parts);
        BigDecimal acc = zero();
        for (int i = 0; i < parts - 1; i++) {
            result.add(base);
            acc = acc.add(base);
        }
        result.add(t.subtract(acc));
        return result;
    }
}
