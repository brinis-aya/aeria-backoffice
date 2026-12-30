package fr.aeria.backoffice;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

import fr.aeria.backoffice.service.SupervisionService;

/** RG14 fed by module 1: its REST API is played by a small HTTP server. */
class SupervisionTest extends DatabaseTest {

    private HttpServer module1;
    private String body;
    private int status = 200;

    @BeforeEach
    void start() throws IOException {
        module1 = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        module1.createContext("/api/sensors", exchange -> {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        module1.start();
    }

    @AfterEach
    void stop() {
        module1.stop(0);
    }

    private void superviser() {
        new SupervisionService(jdbc, db, "http://127.0.0.1:" + module1.getAddress().getPort()).detecter();
    }

    private static String capteur(String id, long acceptes, long rejetes) {
        return """
                {"id":"%s","lastSeen":"%s","messageCount":%d,"rejectedCount":%d}""".formatted(id, Instant.now(), acceptes, rejetes);
    }

    private Map<String, Object> compteurs(String id) {
        return jdbc.queryForMap("SELECT messages_recus, messages_rejetes, derniere_communication FROM capteur WHERE id = ?", id);
    }

    private int derives(String id) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM ticket WHERE capteur_id = ? AND type_code = 'derive'
                AND statut IN ('ouvert', 'assigne', 'en_cours')""", Integer.class, id);
    }

    @Test
    void les_messages_recus_comprennent_les_rejetes() {
        String c = capteurLibre("derive");
        body = "[" + capteur(c, 970, 30) + "," + capteur("INCONNU", 1, 0) + "]";
        superviser();
        assertThat(compteurs(c)).containsEntry("messages_recus", 1000L).containsEntry("messages_rejetes", 30L);
        assertThat(derives(c)).isZero();   // 3 %
    }

    @Test
    void un_capteur_dont_tout_est_rejete_ouvre_un_ticket() {
        String c = capteurLibre("derive");
        body = "[" + capteur(c, 0, 500) + "]";
        superviser();
        assertThat(derives(c)).isEqualTo(1);
    }

    @Test
    void module_1_en_panne_les_donnees_connues_sont_gardees() {
        String c = capteurLibre("derive");
        Map<String, Object> avant = compteurs(c);
        status = 500;
        body = "{}";
        superviser();
        assertThat(compteurs(c)).isEqualTo(avant);
    }
}
