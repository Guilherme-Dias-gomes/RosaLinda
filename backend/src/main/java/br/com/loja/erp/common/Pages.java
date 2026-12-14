package br.com.loja.erp.common;

import java.util.Map;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Paginacao com tamanho maximo e ordenacao restrita a campos permitidos. */
public final class Pages {

    public static final int MAX_SIZE = 100;

    private Pages() {}

    /**
     * @param sort      formato "campo,asc|desc" vindo da API
     * @param allowed   mapa nome publico -> propriedade JPA
     * @param fallback  ordenacao padrao
     */
    public static Pageable of(int page, int size, String sort, Map<String, String> allowed, Sort fallback) {
        if (page < 0) {
            throw BusinessException.badRequest("PAGINA_INVALIDA", "Pagina invalida.");
        }
        int safeSize = Math.min(Math.max(size, 1), MAX_SIZE);
        Sort s = fallback;
        if (sort != null && !sort.isBlank()) {
            String[] parts = sort.split(",");
            String property = allowed.get(parts[0].trim());
            if (property == null) {
                throw BusinessException.badRequest("ORDENACAO_INVALIDA", "Campo de ordenacao nao permitido: " + parts[0]);
            }
            boolean desc = parts.length > 1 && parts[1].trim().equalsIgnoreCase("desc");
            s = desc ? Sort.by(property).descending() : Sort.by(property).ascending();
        }
        return PageRequest.of(page, safeSize, s);
    }
}
