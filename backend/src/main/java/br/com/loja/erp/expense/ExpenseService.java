package br.com.loja.erp.expense;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.loja.erp.audit.AuditService;
import br.com.loja.erp.common.BusinessException;
import br.com.loja.erp.common.Money;
import br.com.loja.erp.common.NotFoundException;
import br.com.loja.erp.expense.ExpenseDtos.ExpenseRequest;
import br.com.loja.erp.expense.ExpenseDtos.ExpenseResponse;
import br.com.loja.erp.security.CurrentUser;

@Service
public class ExpenseService {

    private final ExpenseRepository expenses;
    private final ExpenseCategoryRepository categories;
    private final AuditService audit;
    private final Clock clock;

    public ExpenseService(ExpenseRepository expenses, ExpenseCategoryRepository categories, AuditService audit,
                          Clock clock) {
        this.expenses = expenses;
        this.categories = categories;
        this.audit = audit;
        this.clock = clock;
    }

    public record Result(Expense expense, boolean created) {}

    @Transactional(readOnly = true)
    public Page<Expense> search(ExpenseStatus status, Long categoryId, String q, String dateField, LocalDate from,
                                LocalDate to, Pageable pageable) {
        String field = dateField == null ? "DUE" : dateField;
        if (!field.matches("DUE|COMPETENCE|PAID")) {
            throw BusinessException.badRequest("FILTRO_INVALIDO", "Campo de data invalido.");
        }
        return expenses.search(status, categoryId, q == null || q.isBlank() ? null : q.trim(), field,
                from == null ? LocalDate.of(1900, 1, 1) : from, to == null ? LocalDate.of(9999, 12, 31) : to,
                pageable);
    }

    @Transactional(readOnly = true)
    public Expense get(Long id) {
        Expense e = expenses.findById(id).orElseThrow(() -> new NotFoundException("Despesa nao encontrada."));
        e.getCategory().getName();
        return e;
    }

    @Transactional
    public Result create(ExpenseRequest req, String idempotencyKey) {
        Optional<Expense> existing = expenses.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            existing.get().getCategory().getName();
            return new Result(existing.get(), false);
        }
        Expense e = new Expense();
        e.setIdempotencyKey(idempotencyKey);
        e.setCreatedBy(CurrentUser.get().id());
        apply(e, req);
        if (req.paidDate() != null) {
            if (req.paymentMethod() == null) {
                throw BusinessException.badRequest("FORMA_PAGAMENTO_OBRIGATORIA", "Informe a forma de pagamento.");
            }
            e.setPaidDate(req.paidDate());
            e.setPaymentMethod(req.paymentMethod());
            e.setStatus(ExpenseStatus.PAGA);
        } else {
            e.setStatus(ExpenseStatus.PENDENTE);
        }
        expenses.saveAndFlush(e);
        audit.log("CRIAR_DESPESA", "EXPENSE", e.getId(), "valor=" + e.getAmount() + " status=" + e.getStatus());
        return new Result(e, true);
    }

    @Transactional
    public Expense update(Long id, ExpenseRequest req) {
        Expense e = get(id);
        if (e.getStatus() != ExpenseStatus.PENDENTE) {
            throw new BusinessException("DESPESA_NAO_EDITAVEL", "Somente despesas pendentes podem ser editadas.");
        }
        apply(e, req);
        audit.log("ALTERAR_DESPESA", "EXPENSE", id, "valor=" + e.getAmount());
        return e;
    }

    @Transactional
    public Expense pay(Long id, LocalDate paidDate, ExpensePaymentMethod method) {
        Expense e = get(id);
        if (e.getStatus() != ExpenseStatus.PENDENTE) {
            throw new BusinessException("DESPESA_NAO_PENDENTE", "A despesa nao esta pendente.");
        }
        if (paidDate.isAfter(LocalDate.now(clock))) {
            throw BusinessException.badRequest("DATA_INVALIDA", "A data de pagamento nao pode ser futura.");
        }
        e.setPaidDate(paidDate);
        e.setPaymentMethod(method);
        e.setStatus(ExpenseStatus.PAGA);
        audit.log("PAGAR_DESPESA", "EXPENSE", id, "valor=" + e.getAmount() + " data=" + paidDate);
        return e;
    }

    @Transactional
    public Expense cancel(Long id, String reason) {
        Expense e = get(id);
        if (e.getStatus() == ExpenseStatus.CANCELADA) {
            throw new BusinessException("DESPESA_JA_CANCELADA", "A despesa ja esta cancelada.");
        }
        String previous = e.getStatus().name();
        e.setStatus(ExpenseStatus.CANCELADA);
        audit.log("CANCELAR_DESPESA", "EXPENSE", id, "status anterior=" + previous + " motivo=" + reason.trim());
        return e;
    }

    public ExpenseResponse toResponse(Expense e) {
        boolean overdue = e.getStatus() == ExpenseStatus.PENDENTE && e.getDueDate().isBefore(LocalDate.now(clock));
        return new ExpenseResponse(e.getId(), e.getDescription(), e.getCategory().getId(), e.getCategory().getName(),
                e.getAmount(), e.getCompetenceDate(), e.getDueDate(), e.getPaidDate(), e.getPaymentMethod(),
                e.getStatus(), overdue, e.getNotes(), e.getCreatedAt());
    }

    private void apply(Expense e, ExpenseRequest req) {
        ExpenseCategory c = categories.findById(req.categoryId())
                .orElseThrow(() -> new NotFoundException("Categoria de despesa nao encontrada."));
        e.setDescription(req.description().trim());
        e.setCategory(c);
        e.setAmount(Money.of(req.amount()));
        e.setCompetenceDate(req.competenceDate());
        e.setDueDate(req.dueDate());
        e.setNotes(req.notes() == null || req.notes().isBlank() ? null : req.notes().trim());
    }
}
