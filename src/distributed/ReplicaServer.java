package distributed;

import java.sql.SQLException;
import java.util.Comparator;
import java.util.List;

import distributed.DatabaseClient.Profil;

final class ReplicaServer {
    record Evenement(Profil profil, int horloge, String origine) {
        static final Comparator<Evenement> ORDRE = Comparator.comparingInt(Evenement::horloge)
                .thenComparing(Evenement::origine);
    }

    private final String id;
    private final DatabaseClient base;
    private int horlogeLamport;

    ReplicaServer(String id) {
        this.id = id;
        base = new DatabaseClient("replica_" + id);
    }

    DatabaseClient base() {
        return base;
    }

    Profil lire() throws SQLException {
        return base.lire();
    }

    void modifierEmail(String email) throws SQLException {
        base.modifierEmail(email);
    }

    void copier(Profil profil) throws SQLException {
        base.ecrire(profil);
    }

    Evenement produireEvenement(String email) throws SQLException {
        modifierEmail(email);
        return new Evenement(lire(), ++horlogeLamport, id);
    }

    void appliquer(List<Evenement> evenements) throws SQLException {
        for (Evenement evenement : evenements) {
            if (!id.equals(evenement.origine())) {
                horlogeLamport = Math.max(horlogeLamport, evenement.horloge()) + 1;
            }
            copier(evenement.profil());
            System.out.printf("  [Bdd %s] applique %s (t=%d), email=%s, horloge locale=%d%n",
                    id, evenement.origine(), evenement.horloge(), evenement.profil().email(), horlogeLamport);
        }
    }
}
