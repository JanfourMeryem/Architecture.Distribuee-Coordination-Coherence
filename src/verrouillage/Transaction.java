package verrouillage;

import java.util.concurrent.CountDownLatch;

final class Transaction implements Runnable {
    private final String nom;
    private final RessourcePartagee ressource;
    private final GestionVerrou gestion;
    private final CountDownLatch depart;

    Transaction(String nom, RessourcePartagee ressource, GestionVerrou gestion, CountDownLatch depart) {
        this.nom = nom;
        this.ressource = ressource;
        this.gestion = gestion;
        this.depart = depart;
    }

    @Override
    public void run() {
        try {
            depart.await();
            // Phase d’acquisition : une seule ressource à verrouiller.
            gestion.verrouiller(nom);
            try {
                Thread.sleep(500);
                ressource.incrementer(nom);
            } finally {
                // Phase de libération : aucune acquisition après cette instruction.
                gestion.deverrouiller(nom);
            }
        } catch (InterruptedException interruption) {
            Thread.currentThread().interrupt();
        }
    }
}
