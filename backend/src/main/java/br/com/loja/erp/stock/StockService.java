package br.com.loja.erp.stock;

import java.util.List;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import br.com.loja.erp.audit.AuditService;
import br.com.loja.erp.catalog.Product;
import br.com.loja.erp.catalog.ProductRepository;
import br.com.loja.erp.common.BusinessException;
import br.com.loja.erp.common.NotFoundException;
import br.com.loja.erp.security.CurrentUser;

/**
 * Unico ponto que altera o saldo de estoque. Cada alteracao:
 * 1) e feita por UPDATE condicional (nunca deixa o saldo negativo, mesmo com concorrencia);
 * 2) gera uma linha em stock_movements com o saldo resultante.
 */
@Service
public class StockService {

    @PersistenceContext
    private EntityManager em;

    private final ProductRepository products;
    private final StockMovementRepository movements;
    private final AuditService audit;

    public StockService(ProductRepository products, StockMovementRepository movements, AuditService audit) {
        this.products = products;
        this.movements = movements;
        this.audit = audit;
    }

    @Transactional
    public StockMovement registerEntry(Long productId, int quantity, String reason) {
        if (quantity <= 0) {
            throw BusinessException.badRequest("QUANTIDADE_INVALIDA", "A quantidade de entrada deve ser maior que zero.");
        }
        Product p = requireProduct(productId);
        StockMovement m = move(p.getId(), quantity, MovementType.ENTRADA, reason, null);
        audit.log("ENTRADA_ESTOQUE", "PRODUCT", productId, "qtd=" + quantity + " saldo=" + m.getBalanceAfter());
        return m;
    }

    /** Ajuste de inventario: exige justificativa. delta positivo ou negativo. */
    @Transactional
    public StockMovement registerAdjustment(Long productId, int delta, String reason) {
        if (delta == 0) {
            throw BusinessException.badRequest("QUANTIDADE_INVALIDA", "O ajuste nao pode ser zero.");
        }
        if (reason == null || reason.isBlank()) {
            throw BusinessException.badRequest("JUSTIFICATIVA_OBRIGATORIA", "Informe a justificativa do ajuste.");
        }
        requireProduct(productId);
        MovementType type = delta > 0 ? MovementType.AJUSTE_POSITIVO : MovementType.AJUSTE_NEGATIVO;
        StockMovement m = move(productId, delta, type, reason, null);
        audit.log("AJUSTE_ESTOQUE", "PRODUCT", productId, "delta=" + delta + " saldo=" + m.getBalanceAfter()
                + " motivo=" + reason);
        return m;
    }

    /** Usado pela venda e pelo cancelamento, dentro da transacao deles. */
    @Transactional(propagation = Propagation.MANDATORY)
    public StockMovement move(Long productId, int delta, MovementType type, String reason, Long saleId) {
        @SuppressWarnings("unchecked")
        List<Number> result = em.createNativeQuery("""
                UPDATE erp.products
                   SET stock_quantity = stock_quantity + :delta, updated_at = now()
                 WHERE id = :id AND stock_quantity + :delta >= 0
                RETURNING stock_quantity
                """)
                .setParameter("delta", delta)
                .setParameter("id", productId)
                .getResultList();
        if (result.isEmpty()) {
            Product p = products.findById(productId).orElseThrow(() -> new NotFoundException("Produto nao encontrado."));
            em.refresh(p);
            throw new BusinessException("ESTOQUE_INSUFICIENTE", "Estoque insuficiente para " + p.getName()
                    + " (SKU " + p.getSku() + "): disponivel " + p.getStockQuantity() + ", solicitado " + Math.abs(delta) + ".");
        }
        StockMovement m = new StockMovement();
        m.setProductId(productId);
        m.setType(type);
        m.setQuantity(delta);
        m.setBalanceAfter(result.get(0).intValue());
        m.setReason(reason == null || reason.isBlank() ? null : reason.trim());
        m.setSaleId(saleId);
        m.setUserId(CurrentUser.get().id());
        return movements.save(m);
    }

    private Product requireProduct(Long id) {
        return products.findById(id).orElseThrow(() -> new NotFoundException("Produto nao encontrado."));
    }
}
