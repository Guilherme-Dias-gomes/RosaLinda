package br.com.loja.erp.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import br.com.loja.erp.audit.AuditService;
import br.com.loja.erp.common.BusinessException;
import br.com.loja.erp.customer.Customer;
import br.com.loja.erp.customer.CustomerRepository;
import br.com.loja.erp.finance.FinanceDtos.InstallmentView;
import br.com.loja.erp.finance.FinanceDtos.PaymentRequest;
import br.com.loja.erp.sales.SaleRepository;
import br.com.loja.erp.security.AuthenticatedUser;
import br.com.loja.erp.user.Role;

/** Teste unitario (Mockito) das regras de alocacao de pagamento. */
@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock PaymentRepository payments;
    @Mock CustomerRepository customers;
    @Mock SaleRepository sales;
    @Mock FinanceQueries queries;
    @Mock AuditService audit;

    PaymentService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-14T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
        service = new PaymentService(payments, customers, sales, queries, audit, clock);
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new AuthenticatedUser(7L, "Vend", "v@x", Role.VENDEDOR), null, List.of()));
        Customer c = new Customer();
        c.setId(1L);
        lenient().when(customers.findByIdForUpdate(1L)).thenReturn(Optional.of(c));
        lenient().when(payments.findByIdempotencyKey(any())).thenReturn(Optional.empty());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private static InstallmentView inst(long id, String amount, String paid, LocalDate due) {
        BigDecimal a = new BigDecimal(amount);
        BigDecimal p = new BigDecimal(paid);
        return new InstallmentView(id, 10L, 1000L, 1L, "C", 1, due, a, p, a.subtract(p), false, 0);
    }

    @Test
    void alocaNasParcelasMaisAntigasPrimeiro() {
        when(queries.openInstallments(1L, null)).thenReturn(List.of(
                inst(1, "50.00", "20.00", LocalDate.of(2026, 11, 1)),
                inst(2, "50.00", "0.00", LocalDate.of(2026, 12, 1)),
                inst(3, "50.00", "0.00", LocalDate.of(2027, 1, 1))));
        when(payments.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));

        service.register(new PaymentRequest(1L, null, new BigDecimal("60.00"), PaymentMethod.PIX, null),
                "chave-unitaria-0001");

        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(payments).saveAndFlush(captor.capture());
        Payment p = captor.getValue();
        assertThat(p.getAllocations()).extracting(PaymentAllocation::getInstallmentId).containsExactly(1L, 2L);
        assertThat(p.getAllocations()).extracting(PaymentAllocation::getAmount)
                .containsExactly(new BigDecimal("30.00"), new BigDecimal("30.00"));
        assertThat(p.getUserId()).isEqualTo(7L);
    }

    @Test
    void rejeitaValorAcimaDoSaldo() {
        when(queries.openInstallments(1L, null)).thenReturn(List.of(inst(1, "50.00", "0.00", LocalDate.of(2026, 12, 1))));
        assertThatThrownBy(() -> service.register(
                new PaymentRequest(1L, null, new BigDecimal("50.01"), PaymentMethod.PIX, null), "chave-unitaria-0002"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("excede");
        verify(payments, never()).saveAndFlush(any());
    }

    @Test
    void rejeitaMaisDeDuasCasasDecimais() {
        assertThatThrownBy(() -> service.register(
                new PaymentRequest(1L, null, new BigDecimal("10.005"), PaymentMethod.PIX, null), "chave-unitaria-0003"))
                .isInstanceOf(BusinessException.class);
    }
}
