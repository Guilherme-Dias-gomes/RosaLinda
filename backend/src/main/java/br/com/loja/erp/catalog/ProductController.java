package br.com.loja.erp.catalog;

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

import br.com.loja.erp.catalog.CatalogDtos.ProductRequest;
import br.com.loja.erp.catalog.CatalogDtos.ProductResponse;
import br.com.loja.erp.common.PageResponse;
import br.com.loja.erp.common.Pages;
import br.com.loja.erp.security.CurrentUser;

@RestController
@RequestMapping("/api/v1/products")
@PreAuthorize("hasAnyRole('ADMIN','VENDEDOR')")
public class ProductController {

    private static final Map<String, String> SORTS = Map.of("name", "name", "sku", "sku",
            "stockQuantity", "stockQuantity", "salePrice", "salePrice", "createdAt", "createdAt");

    private final ProductService service;

    public ProductController(ProductService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<ProductResponse> list(@RequestParam(required = false) String q,
                                              @RequestParam(required = false) Long categoryId,
                                              @RequestParam(required = false) Boolean active,
                                              @RequestParam(required = false) String stock,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size,
                                              @RequestParam(required = false) String sort) {
        boolean admin = CurrentUser.isAdmin();
        return PageResponse.of(service.search(q, categoryId, active, stock,
                        Pages.of(page, size, sort, SORTS, Sort.by("name"))),
                p -> ProductResponse.from(p, admin));
    }

    @GetMapping("/{id}")
    public ProductResponse get(@PathVariable Long id) {
        return ProductResponse.from(service.get(id), CurrentUser.isAdmin());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ProductResponse create(@Valid @RequestBody ProductRequest req) {
        return ProductResponse.from(service.create(req), true);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ProductResponse update(@PathVariable Long id, @Valid @RequestBody ProductRequest req) {
        return ProductResponse.from(service.update(id, req), true);
    }
}
