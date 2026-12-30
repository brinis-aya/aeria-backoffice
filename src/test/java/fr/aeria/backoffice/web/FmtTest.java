package fr.aeria.backoffice.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

/** Formatting helpers used by every page; dates are shown in French local time. */
class FmtTest {

    private final Fmt fmt = new Fmt();

    @Test
    void statuts_et_priorites_en_toutes_lettres() {
        assertThat(fmt.statut("en_cours")).isEqualTo("En cours");
        assertThat(fmt.statut("inconnu")).isEqualTo("inconnu");
        assertThat(fmt.statut(null)).isEmpty();
        assertThat(fmt.priorite((short) 1)).isEqualTo("P1 urgente");
        assertThat(fmt.priorite(3)).isEqualTo("P3 normale");
        assertThat(fmt.priorite(null)).isEmpty();
    }

    @Test
    void dates_a_l_heure_francaise_ete_comme_hiver() {
        assertThat(fmt.dateHeure(Timestamp.from(Instant.parse("2026-01-31T23:30:00Z")))).isEqualTo("01/02/2026 00:30");
        assertThat(fmt.dateHeure(Timestamp.from(Instant.parse("2026-07-01T10:00:00Z")))).isEqualTo("01/07/2026 12:00");
        assertThat(fmt.date(Date.valueOf("2026-03-29"))).isEqualTo("29/03/2026");   // the day the clocks change
        assertThat(fmt.date(LocalDate.of(2026, 12, 31))).isEqualTo("31/12/2026");
        assertThat(fmt.date(null)).isEqualTo("-");
    }

    @Test
    void mois_et_nombres_a_la_francaise() {
        assertThat(fmt.mois(Date.valueOf("2026-08-01"))).isEqualTo("Août 2026");
        assertThat(fmt.mois(null)).isEqualTo("-");
        assertThat(fmt.nombre(new BigDecimal("99.50"))).isEqualTo("99,5");
        assertThat(fmt.nombre(new BigDecimal("100"))).isEqualTo("100");   // not 1E+2
        assertThat(fmt.nombre(12.5)).isEqualTo("12,5");
        assertThat(fmt.nombre(null)).isEqualTo("-");
    }
}
