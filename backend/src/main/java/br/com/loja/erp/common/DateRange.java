package br.com.loja.erp.common;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/** Periodo [from, to] em datas locais da loja, convertido para instantes [inicio, fim). */
public record DateRange(LocalDate from, LocalDate to, ZoneId zone) {

    public static final int MAX_DAYS = 3660;

    /** Filtro opcional de listagens: sem data inicial = todo o historico (sem limite de periodo). */
    public static DateRange optional(LocalDate from, LocalDate to, Clock clock) {
        LocalDate f = from == null ? LocalDate.of(2000, 1, 1) : from;
        LocalDate t = to == null ? LocalDate.now(clock).plusDays(1) : to;
        if (t.isBefore(f)) {
            throw BusinessException.badRequest("PERIODO_INVALIDO", "A data final deve ser igual ou posterior a inicial.");
        }
        return new DateRange(f, t, clock.getZone());
    }

    public static DateRange of(LocalDate from, LocalDate to, Clock clock) {
        LocalDate today = LocalDate.now(clock);
        LocalDate f = from == null ? today.withDayOfMonth(1) : from;
        LocalDate t = to == null ? today : to;
        if (t.isBefore(f)) {
            throw BusinessException.badRequest("PERIODO_INVALIDO", "A data final deve ser igual ou posterior a inicial.");
        }
        if (ChronoUnit.DAYS.between(f, t) > MAX_DAYS) {
            throw BusinessException.badRequest("PERIODO_INVALIDO", "Periodo maximo de 10 anos.");
        }
        return new DateRange(f, t, clock.getZone());
    }

    public Instant start() {
        return from.atStartOfDay(zone).toInstant();
    }

    public Instant endExclusive() {
        return to.plusDays(1).atStartOfDay(zone).toInstant();
    }
}
