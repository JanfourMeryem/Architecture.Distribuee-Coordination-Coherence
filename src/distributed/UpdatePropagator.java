package distributed;

import java.sql.SQLException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import distributed.DatabaseClient.Profil;

final class UpdatePropagator extends Thread implements AutoCloseable {
    record Livraison(Profil profil, long instantNanos) {}

    static final int PERIODE_MS = 5000;
    private final ReplicaServer source;
    private final ReplicaServer destination;
    private final CompletableFuture<Livraison> premiereLivraison = new CompletableFuture<>();
    private final CountDownLatch premierCycle = new CountDownLatch(1);
    private boolean enPause;

    UpdatePropagator(ReplicaServer source, ReplicaServer destination) {
        super("Propagation A vers B");
        this.source = source;
        this.destination = destination;
    }

    synchronized void mettreEnPause() {
        enPause = true;
    }

    synchronized void reprendre() {
        enPause = false;
    }

    boolean attendrePremierCycle() throws InterruptedException {
        return premierCycle.await(PERIODE_MS + 4000L, TimeUnit.MILLISECONDS);
    }

    Livraison attendreLivraison() throws Exception {
        return premiereLivraison.get(PERIODE_MS + 4000L, TimeUnit.MILLISECONDS);
    }

    @Override
    public void run() {
        try {
            while (!isInterrupted()) {
                Thread.sleep(PERIODE_MS);
                propagerSiActif();
                premierCycle.countDown();
            }
        } catch (InterruptedException interruption) {
            interrupt();
        } catch (SQLException erreur) {
            premiereLivraison.completeExceptionally(erreur);
        }
    }

    private synchronized void propagerSiActif() throws SQLException {
        if (enPause) {
            System.out.println("  Cycle de propagation ignoré pendant la partition.");
            return;
        }
        Profil profil = source.lire();
        destination.copier(profil);
        long instantNanos = System.nanoTime();
        System.out.printf("  Propagation A vers B terminée, version %d.%n", profil.version());
        premiereLivraison.complete(new Livraison(profil, instantNanos));
    }

    @Override
    public void close() throws InterruptedException {
        interrupt();
        join();
    }
}
