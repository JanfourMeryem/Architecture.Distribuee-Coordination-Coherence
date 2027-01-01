package verrouillage;

import java.util.concurrent.locks.ReentrantLock;

final class GestionVerrou {
    private final ReentrantLock verrou = new ReentrantLock();

    void verrouiller(String transaction) throws InterruptedException {
        System.out.printf("  %s demande le verrou.%n", transaction);
        verrou.lockInterruptibly();
        System.out.printf("  %s obtient le verrou.%n", transaction);
    }

    void deverrouiller(String transaction) {
        System.out.printf("  %s libère le verrou.%n", transaction);
        verrou.unlock();
    }
}
