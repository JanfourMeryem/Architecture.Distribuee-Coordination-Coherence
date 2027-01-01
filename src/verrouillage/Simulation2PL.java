package verrouillage;

import java.util.concurrent.CountDownLatch;

public final class Simulation2PL {
    public static void main(String[] args) throws InterruptedException {
        System.out.println("=== D.1 2PL sur une ressource ===");
        RessourcePartagee ressource = new RessourcePartagee();
        GestionVerrou gestion = new GestionVerrou();
        CountDownLatch depart = new CountDownLatch(1);
        Thread t1 = new Thread(new Transaction("T1", ressource, gestion, depart), "T1");
        Thread t2 = new Thread(new Transaction("T2", ressource, gestion, depart), "T2");
        t1.start();
        t2.start();
        depart.countDown();
        t1.join();
        t2.join();
        if (ressource.getValeur() != 2) {
            throw new IllegalStateException("Les deux transactions doivent avoir modifié la ressource.");
        }
        System.out.println("Valeur finale = 2. Les deux transactions sont terminées.");
    }
}
