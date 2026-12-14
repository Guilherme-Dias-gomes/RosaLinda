package br.com.loja.erp.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Teste 17: arredondamento monetario. */
class MoneyTest {

    @Test
    void divideEmParcelasComSomaExata() {
        assertThat(Money.split(new BigDecimal("100.00"), 3))
                .containsExactly(new BigDecimal("33.33"), new BigDecimal("33.33"), new BigDecimal("33.34"));
        assertThat(Money.split(new BigDecimal("0.05"), 3))
                .containsExactly(new BigDecimal("0.01"), new BigDecimal("0.01"), new BigDecimal("0.03"));
        assertThat(Money.split(new BigDecimal("10"), 1)).containsExactly(new BigDecimal("10.00"));
    }

    @ParameterizedTest
    @CsvSource({"100.00,3", "250.00,7", "0.01,1", "999999.99,24", "150.10,4"})
    void somaDasParcelasIgualAoTotal(String total, int parts) {
        List<BigDecimal> split = Money.split(new BigDecimal(total), parts);
        assertThat(split).hasSize(parts);
        assertThat(split.stream().reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo(total);
        assertThat(split).allMatch(v -> v.scale() == 2);
    }

    @Test
    void arredondamentoBancarioEValidacaoDeEscala() {
        assertThat(Money.of(new BigDecimal("2.345"))).isEqualByComparingTo("2.34");
        assertThat(Money.of(new BigDecimal("2.355"))).isEqualByComparingTo("2.36");
        assertThat(Money.hasValidScale(new BigDecimal("10.50"))).isTrue();
        assertThat(Money.hasValidScale(new BigDecimal("10.505"))).isFalse();
        assertThatThrownBy(() -> Money.split(BigDecimal.TEN, 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
