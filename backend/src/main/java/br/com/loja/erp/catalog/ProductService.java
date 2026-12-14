package br.com.loja.erp.catalog;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.loja.erp.audit.AuditService;
import br.com.loja.erp.catalog.CatalogDtos.ProductRequest;
import br.com.loja.erp.common.BusinessException;
import br.com.loja.erp.common.Money;
import br.com.loja.erp.common.NotFoundException;
import br.com.loja.erp.stock.MovementType;
import br.com.loja.erp.stock.StockService;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@Service
public class ProductService {

    @PersistenceContext
    private EntityManager em;

    private final ProductRepository products;
    private final CategoryService categories;
    private final StockService stock;
    private final AuditService audit;

    public ProductService(ProductRepository products, CategoryService categories, StockService stock,
                          AuditService audit) {
        this.products = products;
        this.categories = categories;
        this.stock = stock;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page<Product> search(String q, Long categoryId, Boolean active, String stockFilter, Pageable pageable) {
        if (stockFilter != null && !stockFilter.matches("SEM_ESTOQUE|BAIXO|DISPONIVEL")) {
            throw BusinessException.badRequest("FILTRO_INVALIDO", "Filtro de estoque invalido.");
        }
        return products.search(q == null || q.isBlank() ? null : q.trim(), categoryId, active, stockFilter, pageable);
    }

    @Transactional(readOnly = true)
    public Product get(Long id) {
        Product p = products.findById(id).orElseThrow(() -> new NotFoundException("Produto nao encontrado."));
        p.getCategory().getName();
        return p;
    }

    @Transactional
    public Product create(ProductRequest req) {
        validateUnique(req, null);
        Product p = new Product();
        apply(p, req);
        products.saveAndFlush(p);
        int initial = req.initialStock() == null ? 0 : req.initialStock();
        if (initial > 0) {
            stock.move(p.getId(), initial, MovementType.ENTRADA, "Estoque inicial no cadastro", null);
        }
        audit.log("CRIAR_PRODUTO", "PRODUCT", p.getId(),
                "sku=" + p.getSku() + " custo=" + p.getCostPrice() + " venda=" + p.getSalePrice() + " estoque=" + initial);
        em.refresh(p);
        p.getCategory().getName();
        return p;
    }

    /** Nao altera estoque: use entradas/ajustes. Alteracoes de preco sao auditadas. */
    @Transactional
    public Product update(Long id, ProductRequest req) {
        Product p = get(id);
        validateUnique(req, id);
        String priceChange = null;
        if (Money.of(req.costPrice()).compareTo(p.getCostPrice()) != 0
                || Money.of(req.salePrice()).compareTo(p.getSalePrice()) != 0) {
            priceChange = "custo " + p.getCostPrice() + "->" + Money.of(req.costPrice())
                    + ", venda " + p.getSalePrice() + "->" + Money.of(req.salePrice());
        }
        apply(p, req);
        if (priceChange != null) {
            audit.log("ALTERAR_PRECO", "PRODUCT", id, priceChange);
        }
        audit.log("ALTERAR_PRODUTO", "PRODUCT", id, null);
        p.getCategory().getName();
        return p;
    }

    private void validateUnique(ProductRequest req, Long id) {
        if (products.skuInUse(req.sku().trim(), id)) {
            throw new BusinessException("SKU_EM_USO", "Ja existe um produto com este SKU.");
        }
        if (req.barcode() != null && !req.barcode().isBlank() && products.barcodeInUse(req.barcode().trim(), id)) {
            throw new BusinessException("CODIGO_BARRAS_EM_USO", "Ja existe um produto com este codigo de barras.");
        }
    }

    private void apply(Product p, ProductRequest req) {
        Category c = categories.get(req.categoryId());
        if (!c.isActive() && (p.getCategory() == null || !p.getCategory().getId().equals(c.getId()))) {
            throw new BusinessException("CATEGORIA_INATIVA", "Categoria inativa.");
        }
        p.setSku(req.sku().trim());
        p.setBarcode(blank(req.barcode()));
        p.setName(req.name().trim());
        p.setCategory(c);
        p.setBrand(blank(req.brand()));
        p.setDescription(blank(req.description()));
        p.setVariationGroup(blank(req.variationGroup()));
        p.setSize(blank(req.size()));
        p.setColor(blank(req.color()));
        p.setCostPrice(Money.of(req.costPrice()));
        p.setSalePrice(Money.of(req.salePrice()));
        p.setMinStock(req.minStock());
        if (req.active() != null) {
            p.setActive(req.active());
        }
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
