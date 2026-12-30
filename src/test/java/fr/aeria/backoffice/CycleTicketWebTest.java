package fr.aeria.backoffice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import fr.aeria.backoffice.config.AeriaUser;

/** The ticket life cycle as a user goes through it, form by form. */
@AutoConfigureMockMvc
class CycleTicketWebTest extends DatabaseTest {

    private static final AeriaUser RESPONSABLE = new AeriaUser("responsable", "x", true, "RESPONSABLE", null);
    private static final int THOMAS = 6;       // both have the HAUTEUR skill
    private static final int TECHNICIEN_4 = 4;

    @Autowired
    MockMvc mvc;

    private ResultActions action(String url, String... params) throws Exception {
        var request = post(url).with(user(RESPONSABLE)).with(csrf());
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mvc.perform(request).andExpect(status().is3xxRedirection());
    }

    private int planifie(int ticket, int technicien, String quand) throws Exception {
        action("/tickets/" + ticket + "/planifier", "technicien", String.valueOf(technicien), "quand", quand)
                .andExpect(flash().attribute("ok", "Intervention planifiée."));
        return jdbc.queryForObject("SELECT max(id) FROM intervention WHERE ticket_id = ?", Integer.class, ticket);
    }

    @Test
    void de_la_planification_a_la_cloture_avec_reouverture() throws Exception {
        int t = ticket(capteurLibre("installation"), "installation");
        int iv = planifie(t, THOMAS, "2033-02-01T09:00");
        String url = "/tickets/" + t + "/interventions/" + iv;
        int piece = jdbc.queryForObject("SELECT id FROM piece WHERE stock > 0 ORDER BY id LIMIT 1", Integer.class);
        int stock = jdbc.queryForObject("SELECT stock FROM piece WHERE id = ?", Integer.class, piece);

        action(url + "/terminer", "resultat", "reussie", "compteRendu", "ok")
                .andExpect(flash().attribute("erreur", "Intervention non démarrée ou déjà terminée."));
        action(url + "/demarrer").andExpect(flash().attributeExists("ok"));
        action(url + "/demarrer").andExpect(flash().attribute("erreur", "Cette intervention a déjà commencé."));
        action(url + "/terminer", "resultat", "reussie", "compteRendu", "  ")
                .andExpect(flash().attribute("erreur", "Le résultat et le compte rendu sont obligatoires."));
        action(url + "/terminer", "resultat", "reussie", "compteRendu", "Capteur déplacé",
                "piece", String.valueOf(piece), "quantite", "1").andExpect(flash().attributeExists("ok"));

        assertThat(statut(t)).isEqualTo("resolu");
        assertThat(jdbc.queryForObject("SELECT stock FROM piece WHERE id = ?", Integer.class, piece)).isEqualTo(stock - 1);
        action("/tickets/" + t + "/rouvrir").andExpect(flash().attributeExists("ok"));
        assertThat(statut(t)).isEqualTo("en_cours");
        action("/tickets/" + t + "/cloturer").andExpect(flash().attribute("erreur", Matchers.startsWith("RG8")));
    }

    @Test
    void une_piece_en_rupture_annule_toute_la_saisie() throws Exception {
        int t = ticket(capteurLibre("installation"), "installation");
        int iv = planifie(t, TECHNICIEN_4, "2033-02-02T09:00");
        String url = "/tickets/" + t + "/interventions/" + iv;
        action(url + "/demarrer");
        action(url + "/terminer", "resultat", "reussie", "compteRendu", "ok", "piece", "1", "quantite", "100000")
                .andExpect(flash().attribute("erreur", Matchers.startsWith("RG7")));
        assertThat(statut(t)).isEqualTo("en_cours");
        assertThat(jdbc.queryForObject("SELECT fin IS NULL FROM intervention WHERE id = ?", Boolean.class, iv)).isTrue();
    }

    @Test
    void un_ticket_inconnu_n_annonce_pas_un_succes() throws Exception {
        for (String a : new String[] {"cloturer", "rouvrir", "annuler"}) {
            action("/tickets/999999/" + a).andExpect(flash().attribute("erreur", "Ticket inconnu."));
        }
        action("/tickets/999999/planifier", "technicien", "6", "quand", "2033-02-03T09:00")
                .andExpect(flash().attribute("erreur", "Ticket inconnu."));
        mvc.perform(get("/tickets/999999").with(user(RESPONSABLE))).andExpect(status().isNotFound());
        mvc.perform(get("/capteurs/INCONNU").with(user(RESPONSABLE))).andExpect(status().isNotFound());
    }

    @Test
    void un_titre_vide_est_refuse() throws Exception {
        String c = capteurLibre("installation");
        action("/tickets/nouveau", "capteur", c, "type", "installation", "titre", "   ")
                .andExpect(flash().attribute("erreur", "Le titre est obligatoire."));
        assertThat(capteurLibre("installation")).isEqualTo(c);
    }
}
