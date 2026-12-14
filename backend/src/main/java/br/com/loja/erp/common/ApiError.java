package br.com.loja.erp.common;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Formato padronizado de erro da API. Nunca contem stacktrace ou detalhes internos. */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ApiError(Instant timestamp, int status, String code, String message, String path,
                       List<FieldError> fields) {

    public record FieldError(String field, String message) {}
}
