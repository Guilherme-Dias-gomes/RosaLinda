package br.com.loja.erp.audit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import br.com.loja.erp.security.CurrentUser;

/**
 * Auditoria minima. Grava na MESMA transacao da operacao auditada: se a operacao
 * for revertida, o registro de auditoria tambem e. Nunca registrar senhas ou tokens.
 */
@Service
public class AuditService {

    private final AuditLogRepository repository;

    public AuditService(AuditLogRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void log(String action, String entity, Long entityId, String details) {
        AuditLog log = new AuditLog();
        log.setUserId(CurrentUser.idOrNull());
        log.setAction(action);
        log.setEntity(entity);
        log.setEntityId(entityId);
        log.setDetails(details == null ? null : details.length() > 2000 ? details.substring(0, 2000) : details);
        repository.save(log);
    }
}
