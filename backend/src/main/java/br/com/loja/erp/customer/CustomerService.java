package br.com.loja.erp.customer;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.loja.erp.audit.AuditService;
import br.com.loja.erp.common.BusinessException;
import br.com.loja.erp.common.NotFoundException;
import br.com.loja.erp.customer.CustomerDtos.CustomerRequest;

@Service
public class CustomerService {

    private final CustomerRepository customers;
    private final AuditService audit;

    public CustomerService(CustomerRepository customers, AuditService audit) {
        this.customers = customers;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page<Customer> search(String q, Boolean active, Pageable pageable) {
        String term = q == null || q.isBlank() ? null : q.trim();
        String digits = term == null ? null : term.replaceAll("\\D", "");
        if (digits != null && digits.length() < 3) {
            digits = null;
        }
        return customers.search(term, digits, active, pageable);
    }

    @Transactional(readOnly = true)
    public Customer get(Long id) {
        return customers.findById(id).orElseThrow(() -> new NotFoundException("Cliente nao encontrado."));
    }

    @Transactional
    public Customer create(CustomerRequest req) {
        Customer c = new Customer();
        apply(c, req);
        if (c.getCpf() != null && customers.existsByCpf(c.getCpf())) {
            throw new BusinessException("CPF_EM_USO", "Ja existe um cliente com este CPF.");
        }
        customers.save(c);
        audit.log("CRIAR_CLIENTE", "CUSTOMER", c.getId(), null);
        return c;
    }

    @Transactional
    public Customer update(Long id, CustomerRequest req) {
        Customer c = get(id);
        apply(c, req);
        if (c.getCpf() != null && customers.existsByCpfAndIdNot(c.getCpf(), id)) {
            throw new BusinessException("CPF_EM_USO", "Ja existe um cliente com este CPF.");
        }
        audit.log("ALTERAR_CLIENTE", "CUSTOMER", c.getId(), null);
        return c;
    }

    /** Exclusao logica: o historico financeiro do cliente e preservado. */
    @Transactional
    public Customer setActive(Long id, boolean active) {
        Customer c = get(id);
        c.setActive(active);
        audit.log(active ? "REATIVAR_CLIENTE" : "DESATIVAR_CLIENTE", "CUSTOMER", id, null);
        return c;
    }

    private static void apply(Customer c, CustomerRequest req) {
        c.setName(req.name().trim());
        c.setPhone(blankToNull(req.phone()));
        c.setEmail(blankToNull(req.email()) == null ? null : req.email().trim().toLowerCase());
        String cpf = blankToNull(req.cpf());
        if (cpf != null) {
            cpf = cpf.replaceAll("\\D", "");
            if (!Cpf.isValid(cpf)) {
                throw BusinessException.badRequest("CPF_INVALIDO", "CPF invalido.");
            }
        }
        c.setCpf(cpf);
        c.setAddress(blankToNull(req.address()));
        c.setNotes(blankToNull(req.notes()));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
