import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public class LamportDistributedMutex {

    private static final int NB_PROCESSUS = 3;
    private static final double PROBABILITE_PANNE = 1.0;

    private static final boolean MODE_COMPARAISON = false;
    private static final int NB_ACCES_PAR_PROCESSUS = 3;

    // ==================== CANAL RESEAU ====================

    static class CanalReseau {

        private final Random random = new Random();
        private static final double PROBABILITE_PERTE = 0.0;

        private final AtomicInteger compteurMessages =
                new AtomicInteger(0);

        private final Map<String, ExecutorService> connexions =
                new ConcurrentHashMap<>();

        private boolean ferme = false;

        public synchronized void envoyerMessage(
                Processus src, Processus dest, Message msg) {

            if (ferme) return;

            compteurMessages.incrementAndGet();
            if (random.nextDouble() < PROBABILITE_PERTE) {
                System.out.println("Message perdu : " + msg.type
                        + " de P" + src.id + " vers P" + dest.id);
                return;
            }

            int delai = 300 + random.nextInt(500);

            String connexion = src.id + "-" + dest.id;

            ExecutorService canal = connexions.computeIfAbsent(
                    connexion,
                    k -> Executors.newSingleThreadExecutor()
            );

            canal.submit(() -> {
                try {
                    Thread.sleep(delai);
                    dest.recevoirMessage(msg);

                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
        }

        public int getNombreMessages() {
            return compteurMessages.get();
        }

        public synchronized void arreter() {
            ferme = true;
            connexions.values().forEach(ExecutorService::shutdown);
        }
    }

    // ==================== TYPES DE MESSAGES ====================

    enum TypeMessage {
        REQUEST, REPLY, RELEASE
    }

    // ==================== MESSAGE ====================

    static class Message {

        TypeMessage type;
        int horloge;
        int idSource;

        public Message(TypeMessage type, int horloge, int idSource) {
            this.type = type;
            this.horloge = horloge;
            this.idSource = idSource;
        }
    }

    // ==================== PROCESSUS ====================

    static class Processus implements Runnable {

        int id;
        int horlogeLamport = 0;

        CanalReseau canal;
        List<Processus> autres;

        volatile boolean enPanne = false;

        private volatile boolean panneDemandee = false;
        private volatile boolean arretDemande = false;

        private long tempsAttenteTotal = 0;
        private int nombreAccesSC = 0;

        Queue<Message> fileRequetes = new PriorityBlockingQueue<>(
                11,
                Comparator.comparingInt((Message m) -> m.horloge)
                        .thenComparingInt(m -> m.idSource)
        );

        Set<Integer> reponsesRecues =
                ConcurrentHashMap.newKeySet();

        public Processus(int id, CanalReseau canal) {
            this.id = id;
            this.canal = canal;
        }

        // Mettre un processus en panne

        public void setEnPanne(boolean enPanne) {
            if (enPanne) {
                panneDemandee = true;
            }
        }

        // Demander l'arret du processus

        public void demanderArret() {
            arretDemande = true;
        }

        // Incrementation de l'horloge logique

        private synchronized void incrementerHorloge() {
            horlogeLamport++;
        }

        // Mise a jour de l'horloge logique

        private synchronized void majHorloge(int autreHorloge) {
            horlogeLamport =
                    Math.max(horlogeLamport, autreHorloge) + 1;
        }

        // Diffusion d'un message

        public synchronized void diffuserMessage(TypeMessage type) {

            incrementerHorloge();

            Message msg = new Message(type, horlogeLamport, id);

            if (type == TypeMessage.REQUEST) {
                reponsesRecues.clear();
                fileRequetes.add(msg);
            }

            for (Processus p : autres) {
                if (p.id != this.id && !p.enPanne) {
                    canal.envoyerMessage(this, p, msg);
                }
            }
        }

        // Rechercher un processus

        private Processus trouverProcessus(int id) {

            return autres.stream()
                    .filter(p -> p.id == id)
                    .findFirst()
                    .orElse(null);
        }

        // Reception et traitement des messages

        public synchronized void recevoirMessage(Message msg) {

            if (enPanne) return;

            majHorloge(msg.horloge);

            switch (msg.type) {

                case REQUEST:

                    fileRequetes.add(msg);

                    incrementerHorloge();

                    canal.envoyerMessage(
                            this,
                            trouverProcessus(msg.idSource),
                            new Message(
                                    TypeMessage.REPLY,
                                    horlogeLamport,
                                    id
                            )
                    );

                    break;

                case REPLY:

                    reponsesRecues.add(msg.idSource);

                    break;

                case RELEASE:

                    fileRequetes.removeIf(
                            m -> m.idSource == msg.idSource
                    );

                    break;
            }
        }

        // Demander l'acces a la section critique

        public void demanderSectionCritique()
                throws InterruptedException {

            if (enPanne) return;

            System.out.println(
                    "P" + id + " demande la section critique"
            );

            long debutAttente = System.nanoTime();
            diffuserMessage(TypeMessage.REQUEST);

            while (!enPanne) {

                synchronized (this) {

                    // Supprimer les demandes des processus en panne

                    fileRequetes.removeIf(m -> {
                        Processus p = trouverProcessus(m.idSource);
                        return p != null && p.enPanne;
                    });

                    // Verifier les reponses des processus actifs

                    boolean toutesReponses = autres.stream()
                            .filter(p -> p.id != id && !p.enPanne)
                            .allMatch(
                                    p -> reponsesRecues.contains(p.id)
                            );

                    Message premier = fileRequetes.peek();

                    // Verifier les deux conditions d'acces

                    if (toutesReponses && premier != null
                            && premier.idSource == id) {
                        break;
                    }
                }

                Thread.sleep(100);
            }

            if (enPanne) return;


            long tempsAttente = System.nanoTime() - debutAttente;

            tempsAttenteTotal += tempsAttente;
            nombreAccesSC++;

            System.out.printf("P%d - Temps d'attente : %.2f ms%n",
                    id, tempsAttente / 1_000_000.0);

            entrerSectionCritique();

            sortirSectionCritique();
        }

        // Entrer dans la section critique

        private void entrerSectionCritique()
                throws InterruptedException {

            synchronized (this) {
                System.out.println(
                        "P" + id
                                + " entre en section critique (horloge="
                                + horlogeLamport + ")"
                );
            }

            Thread.sleep(1000 + new Random().nextInt(1000));
        }

        // Sortir de la section critique

        private synchronized void sortirSectionCritique() {

            System.out.println(
                    "P" + id + " quitte la section critique"
            );

            fileRequetes.removeIf(m -> m.idSource == id);

            diffuserMessage(TypeMessage.RELEASE);

            afficherFile();
        }

        // Afficher la file des demandes

        private synchronized void afficherFile() {

            List<Message> demandes =
                    new ArrayList<>(fileRequetes);

            demandes.sort(
                    Comparator.comparingInt((Message m) -> m.horloge)
                            .thenComparingInt(m -> m.idSource)
            );

            StringBuilder affichage = new StringBuilder(
                    "File de P" + id + " : ["
            );

            demandes.forEach(m -> affichage.append(
                    "P" + m.idSource + " @t=" + m.horloge + " "
            ));

            affichage.append("]");

            System.out.println(affichage);
        }

        public double getTempsAttenteMoyen() {
            if (nombreAccesSC == 0) {
                return 0;
            }

            return tempsAttenteTotal / 1_000_000.0 / nombreAccesSC;
        }

        // Execution du processus

        @Override
        public void run() {

            try {

                while (!enPanne && !arretDemande
                        && (!MODE_COMPARAISON
                        || nombreAccesSC < NB_ACCES_PAR_PROCESSUS)) {

                    if (panneDemandee) {

                        enPanne = true;

                        System.out.println(
                                "P" + id + " tombe en panne !"
                        );

                        break;
                    }

                    demanderSectionCritique();

                    if (!panneDemandee && !arretDemande) {
                        Thread.sleep(2000);
                    }
                }

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    // ==================== MAIN ====================

    public static void main(String[] args)
            throws InterruptedException {

        CanalReseau canal = new CanalReseau();

        List<Processus> processus = new ArrayList<>();

        List<Thread> threads = new ArrayList<>();

        // Creation des trois processus

        for (int i = 1; i <= NB_PROCESSUS; i++) {
            processus.add(new Processus(i, canal));
        }

        // Initialisation de la liste des processus

        for (Processus p : processus) {
            p.autres = processus;
        }

        // Lancement des processus

        System.out.println("=== Debut de la simulation ===");

        for (Processus p : processus) {

            Thread t = new Thread(p);

            threads.add(t);

            t.start();
        }

        // Simulation d'une panne de P2 apres 8 secondes
        if (!MODE_COMPARAISON) {
        Thread.sleep(8000);

        Random random = new Random();

        if (random.nextDouble() < PROBABILITE_PANNE) {
            System.out.println("\n=== Simulation de la panne de P2 ===");
            processus.get(1).setEnPanne(true);
        } else {
            System.out.println("\n=== Aucune panne declenchee ===");
        }



        // Continuer la simulation pendant 12 secondes

        Thread.sleep(12000);

        // Arret des processus

        for (Processus p : processus) {
            p.demanderArret();
        }
        }

        // Attendre la fin des threads

        for (Thread t : threads) {
            t.join();
        }

        // Arret du canal reseau

        canal.arreter();

        // Affichage des statistiques

        System.out.println("\n=== Fin de la simulation ===");

        System.out.println(
                "Nombre total de messages envoyes : "
                        + canal.getNombreMessages()
        );

        System.out.println("\n=== Temps moyens d'attente ===");

        for (Processus p : processus) {
            System.out.printf(
                    "P%d : %.2f ms%n",
                    p.id, p.getTempsAttenteMoyen()
            );
        }
    }
}