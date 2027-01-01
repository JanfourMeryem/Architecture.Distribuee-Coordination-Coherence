package distributed;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

import distributed.DatabaseClient.Profil;
import distributed.ReplicaServer.Evenement;

public final class MainSimulation {
    public static void main(String[] args) throws Exception {
        String choix = args.length == 0 ? "tout" : args[0].toLowerCase(Locale.ROOT);
        if (args.length > 1 || !choix.matches("tout|c[1-7]")) {
            throw new IllegalArgumentException("Utilisation : MainSimulation [tout|c1|c2|c3|c4|c5|c6|c7]");
        }
        boolean premierScenario = true;
        for (int numero = 1; numero <= 7; numero++) {
            if (choix.equals("tout") || choix.equals("c" + numero)) {
                executer(numero, premierScenario);
                premierScenario = false;
            }
        }
    }

    private static void executer(int numero, boolean afficherEtatInitial) throws Exception {
        ReplicaServer a = new ReplicaServer("A");
        ReplicaServer b = new ReplicaServer("B");
        a.copier(DatabaseClient.ALICE);
        b.copier(DatabaseClient.ALICE);
        if (afficherEtatInitial) {
            System.out.println("=== Résultats MySQL : SELECT DATABASE(), VERSION(), id, name, email, version ===");
            System.out.println("  MySQL | Base | ID | Nom | Email | Version");
            a.base().afficherEtatInitial();
            b.base().afficherEtatInitial();
            System.out.println();
        }
        switch (numero) {
            case 1 -> incoherence(a, b);
            case 2 -> propagation(a, b);
            case 3 -> ordonnancement(a, b);
            case 4 -> latence(a, b);
            case 5 -> partition(a, b);
            case 6 -> ecrituresConcurrentes(a);
            case 7 -> convergence(a, b);
            default -> throw new IllegalArgumentException("Scénario inconnu : " + numero);
        }
        System.out.printf("C.%d vérifié.%n%n", numero);
    }

    private static void incoherence(ReplicaServer a, ReplicaServer b) throws Exception {
        System.out.println("=== C.1 Incohérence des répliques ===");
        a.modifierEmail("alice_new@mail.com");
        Profil local = a.lire();
        Profil distant = b.lire();
        afficher("A après l’écriture", local);
        afficher("B lu aussitôt", distant);
        verifier(local.version() == 2 && distant.equals(DatabaseClient.ALICE), "B doit conserver le profil initial");
    }

    private static void propagation(ReplicaServer a, ReplicaServer b) throws Exception {
        System.out.println("=== C.2 Propagation asynchrone toutes les 5 s ===");
        try (UpdatePropagator propagation = new UpdatePropagator(a, b)) {
            propagation.start();
            a.modifierEmail("alice_propagee@mail.com");
            Profil avant = b.lire();
            afficher("B avant propagation", avant);
            propagation.attendreLivraison();
            Profil apres = b.lire();
            afficher("B après propagation", apres);
            verifier(avant.equals(DatabaseClient.ALICE) && apres.equals(a.lire()), "B doit rejoindre A");
        }
    }

    private static void ordonnancement(ReplicaServer a, ReplicaServer b) throws Exception {
        System.out.println("=== C.3 Ordonnancement avec l’horloge de Lamport ===");
        List<Evenement> evenements = simultanement(
                () -> a.produireEvenement("alice_a@mail.com"),
                () -> b.produireEvenement("alice_b@mail.com"));
        Evenement premier = evenements.get(0);
        Evenement second = evenements.get(1);
        verifier(premier.horloge() == second.horloge() && premier.profil().version() == second.profil().version(),
                "Les écritures concurrentes doivent avoir la même horloge et la même version");

        System.out.println("Ordres locaux opposés : A puis B sur A, B puis A sur B.");
        a.appliquer(evenements);
        List<Evenement> ordreInverse = List.of(second, premier);
        b.appliquer(ordreInverse);
        Profil aDesordre = a.lire();
        Profil bDesordre = b.lire();
        afficher("A après désordre", aDesordre);
        afficher("B après désordre", bDesordre);
        verifier(!aDesordre.equals(bDesordre), "Les ordres opposés doivent montrer une divergence");

        System.out.println("Rejeu des mêmes événements par horloge croissante, puis identifiant de serveur.");
        List<Evenement> tries = ordreInverse.stream().sorted(Evenement.ORDRE).toList();
        a.copier(DatabaseClient.ALICE);
        b.copier(DatabaseClient.ALICE);
        a.appliquer(tries);
        b.appliquer(tries);
        Profil aTrie = a.lire();
        Profil bTrie = b.lire();
        afficher("A après rejeu", aTrie);
        afficher("B après rejeu", bTrie);
        verifier(aTrie.equals(second.profil()) && bTrie.equals(second.profil()), "Les deux répliques doivent terminer par B");
    }

    private static void latence(ReplicaServer a, ReplicaServer b) throws Exception {
        System.out.println("=== C.4 Latence aléatoire de 0 à 3 s ===");
        Profil[] envois = new Profil[3];
        for (int index = 0; index < envois.length; index++) {
            a.modifierEmail("alice_" + (index + 1) + "@mail.com");
            envois[index] = a.lire();
            afficher("A, mise à jour rapide", envois[index]);
        }
        Profil recent = envois[envois.length - 1];
        Profil avant = b.lire();
        afficher("B avant livraison", avant);
        verifier(avant.version() < recent.version(), "B doit d’abord être en retard");
        try (var transport = Executors.newSingleThreadExecutor()) {
            transport.submit(() -> {
                for (Profil profil : envois) {
                    int delai = ThreadLocalRandom.current().nextInt(3001);
                    System.out.printf("  Envoi version %d, latence simulée %d ms.%n", profil.version(), delai);
                    Thread.sleep(delai);
                    b.copier(profil);
                    Profil lu = b.lire();
                    String etat = lu.equals(recent) ? "à jour" : "obsolète par rapport à A";
                    afficher("B après livraison, " + etat, lu);
                    verifier(lu.equals(profil), "B doit restituer le profil livré");
                }
                return null;
            }).get(20, TimeUnit.SECONDS);
        }
        verifier(b.lire().equals(recent), "B doit recevoir la dernière version");
    }

    private static void partition(ReplicaServer a, ReplicaServer b) throws Exception {
        System.out.println("=== C.5 Panne et partition ===");
        try (UpdatePropagator propagation = new UpdatePropagator(a, b)) {
            propagation.mettreEnPause();
            propagation.start();
            System.out.println("Propagation suspendue. Chaque serveur reste accessible en écriture.");
            for (int version = 1; version <= 2; version++) {
                a.modifierEmail("alice_partition_a" + version + "@mail.com");
                b.modifierEmail("alice_partition_b" + version + "@mail.com");
                afficher("A pendant la coupure", a.lire());
                afficher("B pendant la coupure", b.lire());
            }
            verifier(propagation.attendrePremierCycle(), "Un cycle doit se produire pendant la coupure");
            Profil avantA = a.lire();
            Profil avantB = b.lire();
            verifier(avantA.version() == 3 && avantB.version() == 3 && !avantA.equals(avantB),
                    "Conflit attendu à version égale");
            System.out.println("Conflit : même version, deux emails. Reprise de la copie de A vers B.");
            propagation.reprendre();
            propagation.attendreLivraison();
            Profil apres = b.lire();
            afficher("B à la reconnexion", apres);
            verifier(apres.equals(avantA), "La copie de A doit remplacer la valeur concurrente de B");
            System.out.printf("  La valeur locale %s a été écrasée sur B.%n", avantB.email());
        }
    }

    private static void ecrituresConcurrentes(ReplicaServer a) throws Exception {
        System.out.println("=== C.6 Écritures concurrentes sur la même ligne de replica_A ===");
        DatabaseClient base = a.base();
        for (int essai = 1; essai <= 3; essai++) {
            base.ecrire(DatabaseClient.ALICE);
            System.out.println("Essai " + essai + " sans verrou de lecture :");
            CyclicBarrier lectures = new CyclicBarrier(2);
            simultanement(
                    () -> base.modifierDansTransaction("email1@mail.com", false, lectures),
                    () -> base.modifierDansTransaction("email2@mail.com", false, lectures));
            Profil resultat = base.lire();
            afficher("A, dernière écriture gagnante", resultat);
            verifier(resultat.version() == 2, "Une incrémentation doit être perdue sans verrou de lecture");
        }

        base.ecrire(DatabaseClient.ALICE);
        System.out.println("Même essai avec SELECT ... FOR UPDATE :");
        List<Profil> ecritures = simultanement(
                () -> base.modifierDansTransaction("email1@mail.com", true, null),
                () -> base.modifierDansTransaction("email2@mail.com", true, null));
        Profil resultat = base.lire();
        afficher("A après les deux transactions", resultat);
        verifier(resultat.version() == 3 && ecritures.stream().map(Profil::version).sorted().toList().equals(List.of(2, 3)),
                "Les deux incrémentations doivent être conservées sous verrou");
    }

    private static void convergence(ReplicaServer a, ReplicaServer b) throws Exception {
        System.out.println("=== C.7 Cohérence éventuelle ===");
        try (UpdatePropagator propagation = new UpdatePropagator(a, b)) {
            a.modifierEmail("alice_convergence@mail.com");
            long debut = System.nanoTime();
            propagation.start();
            Profil avant = b.lire();
            afficher("B lu aussitôt", avant);
            UpdatePropagator.Livraison livraison = propagation.attendreLivraison();
            Profil apres = b.lire();
            afficher("B après convergence", apres);
            verifier(avant.equals(DatabaseClient.ALICE) && apres.equals(livraison.profil()) && apres.equals(a.lire()),
                    "B doit atteindre la nouvelle valeur de A");
            System.out.printf(Locale.ROOT, "Délai de convergence mesuré : %.3f ms%n",
                    (livraison.instantNanos() - debut) / 1_000_000.0);
        }
    }

    private static <T> List<T> simultanement(Callable<T> premiere, Callable<T> seconde) throws Exception {
        CyclicBarrier depart = new CyclicBarrier(2);
        try (var threads = Executors.newFixedThreadPool(2)) {
            Future<T> premier = threads.submit(() -> {
                depart.await(5, TimeUnit.SECONDS);
                return premiere.call();
            });
            Future<T> second = threads.submit(() -> {
                depart.await(5, TimeUnit.SECONDS);
                return seconde.call();
            });
            return List.of(premier.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
        }
    }

    private static void afficher(String libelle, Profil profil) {
        System.out.printf("  %-34s  %s, %s, version %d%n", libelle, profil.nom(), profil.email(), profil.version());
    }

    private static void verifier(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }
}
