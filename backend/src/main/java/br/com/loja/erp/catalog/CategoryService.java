package br.com.loja.erp.catalog;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.loja.erp.audit.AuditService;
import br.com.loja.erp.catalog.CatalogDtos.CategoryRequest;
import br.com.loja.erp.common.BusinessException;
import br.com.loja.erp.common.NotFoundException;

@Service
public class CategoryService {

    private final CategoryRepository categories;
    private final AuditService audit;

    public CategoryService(CategoryRepository categories, AuditService audit) {
        this.categories = categories;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<Category> list() {
        return categories.findAllByOrderByNameAsc();
    }

    @Transactional(readOnly = true)
    public Category get(Long id) {
        return categories.findById(id).orElseThrow(() -> new NotFoundException("Categoria nao encontrada."));
    }

    @Transactional
    public Category create(CategoryRequest req) {
        if (categories.nameInUse(req.name().trim(), null)) {
            throw new BusinessException("CATEGORIA_EXISTENTE", "Ja existe uma categoria com este nome.");
        }
        Category c = new Category();
        c.setName(req.name().trim());
        categories.save(c);
        audit.log("CRIAR_CATEGORIA", "CATEGORY", c.getId(), c.getName());
        return c;
    }

    @Transactional
    public Category update(Long id, CategoryRequest req) {
        Category c = get(id);
        if (categories.nameInUse(req.name().trim(), id)) {
            throw new BusinessException("CATEGORIA_EXISTENTE", "Ja existe uma categoria com este nome.");
        }
        c.setName(req.name().trim());
        if (req.active() != null) {
            c.setActive(req.active());
        }
        audit.log("ALTERAR_CATEGORIA", "CATEGORY", c.getId(), c.getName());
        return c;
    }
}
