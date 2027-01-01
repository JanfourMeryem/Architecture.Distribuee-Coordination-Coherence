package distributed;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ThreadLocalRandom;

final class DatabaseClient {
    record Profil(int id, String nom, String email, int version) {}

    static final Profil ALICE = new Profil(1, "Alice", "alice@mail.com", 1);
    private static final String LIRE = "SELECT id, name, email, version FROM user_profile WHERE id = ?";
    private static final String ECRIRE = "UPDATE user_profile SET name = ?, email = ?, version = ? WHERE id = ?";

    private final String url;
    private final String utilisateur;
    private final String motDePasse;

    DatabaseClient(String base) {
        String port = System.getenv().getOrDefault("TP3_DB_PORT", "3306");
        url = "jdbc:mysql://127.0.0.1:" + port + "/" + base
                + "?connectTimeout=3000&socketTimeout=10000";
        utilisateur = variableRequise("TP3_DB_USER");
        motDePasse = variableRequise("TP3_DB_PASSWORD");
    }

    private static String variableRequise(String nom) {
        String valeur = System.getenv(nom);
        if (valeur == null || valeur.isBlank()) {
            throw new IllegalStateException("Variable d’environnement à renseigner : " + nom);
        }
        return valeur;
    }

    private Connection ouvrir() throws SQLException {
        return DriverManager.getConnection(url, utilisateur, motDePasse);
    }

    Profil lire() throws SQLException {
        try (Connection connexion = ouvrir()) {
            return lire(connexion, false);
        }
    }

    void afficherEtatInitial() throws SQLException {
        String sql = "SELECT DATABASE() AS base, VERSION() AS mysql, id, name, email, version "
                + "FROM user_profile WHERE id = ?";
        try (Connection connexion = ouvrir(); var requete = connexion.prepareStatement(sql)) {
            requete.setInt(1, ALICE.id());
            try (var resultat = requete.executeQuery()) {
                if (!resultat.next()) {
                    throw new SQLException("Profil Alice absent. Exécuter sql/initialiser-repliques.sql.");
                }
                System.out.printf("  %s | %s | %d | %s | %s | %d%n", resultat.getString("mysql"),
                        resultat.getString("base"), resultat.getInt("id"), resultat.getString("name"),
                        resultat.getString("email"), resultat.getInt("version"));
            }
        }
    }

    void modifierEmail(String email) throws SQLException {
        String sql = "UPDATE user_profile SET email = ?, version = version + 1 WHERE id = ?";
        try (Connection connexion = ouvrir(); var requete = connexion.prepareStatement(sql)) {
            requete.setString(1, email);
            requete.setInt(2, ALICE.id());
            verifierMiseAJour(requete.executeUpdate());
        }
    }

    void ecrire(Profil profil) throws SQLException {
        try (Connection connexion = ouvrir()) {
            ecrire(connexion, profil);
        }
    }

    Profil modifierDansTransaction(String email, boolean verrouiller, CyclicBarrier lectures) throws Exception {
        try (Connection connexion = ouvrir()) {
            connexion.setAutoCommit(false);
            try {
                Profil avant = lire(connexion, verrouiller);
                System.out.printf("  %s lit la version %d%n", email, avant.version());
                if (lectures != null) {
                    // Les deux transactions non verrouillées lisent avant la première écriture.
                    lectures.await(5, TimeUnit.SECONDS);
                }
                Thread.sleep(ThreadLocalRandom.current().nextInt(25, 101));
                Profil apres = new Profil(avant.id(), avant.nom(), email, avant.version() + 1);
                ecrire(connexion, apres);
                connexion.commit();
                return apres;
            } catch (Exception erreur) {
                try {
                    connexion.rollback();
                } catch (SQLException erreurAnnulation) {
                    erreur.addSuppressed(erreurAnnulation);
                }
                throw erreur;
            }
        }
    }

    private Profil lire(Connection connexion, boolean verrouiller) throws SQLException {
        String sql = verrouiller ? LIRE + " FOR UPDATE" : LIRE;
        try (var requete = connexion.prepareStatement(sql)) {
            requete.setInt(1, ALICE.id());
            try (var resultat = requete.executeQuery()) {
                if (!resultat.next()) {
                    throw new SQLException("Profil Alice absent. Exécuter sql/initialiser-repliques.sql.");
                }
                return new Profil(resultat.getInt("id"), resultat.getString("name"),
                        resultat.getString("email"), resultat.getInt("version"));
            }
        }
    }

    private void ecrire(Connection connexion, Profil profil) throws SQLException {
        try (var requete = connexion.prepareStatement(ECRIRE)) {
            requete.setString(1, profil.nom());
            requete.setString(2, profil.email());
            requete.setInt(3, profil.version());
            requete.setInt(4, profil.id());
            verifierMiseAJour(requete.executeUpdate());
        }
    }

    private void verifierMiseAJour(int lignes) throws SQLException {
        if (lignes != 1) {
            throw new SQLException("Profil Alice absent. Exécuter sql/initialiser-repliques.sql.");
        }
    }
}
