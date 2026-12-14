package br.com.loja.erp.customer;

import java.util.Map;

import jakarta.validation.Valid;

import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.com.loja.erp.common.PageResponse;
import br.com.loja.erp.common.Pages;
import java.math.BigDecimal;

import org.springframework.data.domain.Page;

import br.com.loja.erp.common.Money;
import br.com.loja.erp.customer.CustomerDtos.CustomerListItem;
import br.com.loja.erp.customer.CustomerDtos.CustomerRequest;
import br.com.loja.erp.finance.FinanceQueries;
import br.com.loja.erp.customer.CustomerDtos.CustomerResponse;

@RestController
@RequestMapping("/api/v1/customers")
@PreAuthorize("hasAnyRole('ADMIN','VENDEDOR')")
public class CustomerController {

    private static final Map<String, String> SORTS = Map.of("name", "name", "createdAt", "createdAt");

    private final CustomerService service;
    private final FinanceQueries finance;

    public CustomerController(CustomerService service, FinanceQueries finance) {
        this.service = service;
        this.finance = finance;
    }

    @GetMapping
    public PageResponse<CustomerListItem> list(@RequestParam(required = false) String q,
                                               @RequestParam(required = false) Boolean active,
                                               @RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "20") int size,
                                               @RequestParam(required = false) String sort) {
        Page<Customer> result = service.search(q, active, Pages.of(page, size, sort, SORTS, Sort.by("name")));
        Map<Long, BigDecimal[]> balances = finance.balancesFor(result.getContent().stream().map(Customer::getId).toList());
        return PageResponse.of(result, c -> {
            BigDecimal[] b = balances.getOrDefault(c.getId(), new BigDecimal[] {Money.zero(), Money.zero()});
            return new CustomerListItem(c.getId(), c.getName(), c.getPhone(), c.getEmail(), c.isActive(), b[0], b[1]);
        });
    }

    @GetMapping("/{id}")
    public CustomerResponse get(@PathVariable Long id) {
        return CustomerResponse.from(service.get(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CustomerResponse create(@Valid @RequestBody CustomerRequest req) {
        return CustomerResponse.from(service.create(req));
    }

    @PutMapping("/{id}")
    public CustomerResponse update(@PathVariable Long id, @Valid @RequestBody CustomerRequest req) {
        return CustomerResponse.from(service.update(id, req));
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public CustomerResponse deactivate(@PathVariable Long id) {
        return CustomerResponse.from(service.setActive(id, false));
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    public CustomerResponse activate(@PathVariable Long id) {
        return CustomerResponse.from(service.setActive(id, true));
    }
}
