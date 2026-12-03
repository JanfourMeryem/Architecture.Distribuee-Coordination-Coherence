import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

public class Processus extends Thread {

    private int id;
    private int clock = 0;
    private List<Processus> autres;
    private Queue<Message> fileMessages = new ConcurrentLinkedQueue<>();
    private boolean enSC = false;
    private Set<Integer> reponsesRecues = new HashSet<>();
    private List<Message> fileDemandes = new ArrayList<>();
    private static final AtomicInteger termines = new AtomicInteger(0);

    public Processus(int id) {
        this.id = id;
    }

    public void setAutres(List<Processus> autres) {
        this.autres = autres;
    }

    // Incrément de l'horloge logique
    private void tick() {
        clock++;
    }

    // Mise à jour de l'horloge à la réception
    private void majHorloge(int autreHorloge) {
        clock = Math.max(clock, autreHorloge) + 1;
    }
    private void envoyer(Message m, Processus dest) {
        dest.recoitMessage(m);
    }
    public synchronized void recoitMessage(Message m) {
        fileMessages.add(m);
    }
    private void broadcast(Message.Type type) {
        tick();
        Message m = new Message(type, id, clock);

        for (Processus p : autres) {
            if (p.id != this.id) {
                envoyer(m, p);
            }
        }
    }
    private void demandeSC() throws InterruptedException {

        tick();
        System.out.println("Processus " + id + " demande SC à t=" + clock);

        Message demande = new Message(Message.Type.REQUEST, id, clock);
        fileDemandes.add(demande);

        reponsesRecues.clear();
        reponsesRecues.add(id);

        // Envoyer la même demande aux autres processus
        for (Processus p : autres) {
            if (p.id != this.id) {
                envoyer(demande, p);
            }
        }

        while (true) {
            traiterMessages();

            // Trier les demandes selon l'horloge puis l'identifiant
            fileDemandes.sort(
                    Comparator.comparingInt((Message m) -> m.timestamp)
                            .thenComparingInt(m -> m.senderId)
            );

            if (reponsesRecues.size() == autres.size()
                    && fileDemandes.get(0).senderId == id) {
                break;
            }

            Thread.sleep(100);
        }

        entrerSC();
    }
    private void entrerSC() throws InterruptedException {
        enSC = true;

        System.out.println("--> Processus " + id
                + " entre en SC (t=" + clock + ")");

        Thread.sleep(1000);

        sortirSC();
    }
    private void sortirSC() {
        enSC = false;

        System.out.println("<-- Processus " + id
                + " quitte SC (t=" + clock + ")");

        fileDemandes.removeIf(m -> m.senderId == id);

        broadcast(Message.Type.RELEASE);
    }
    private Processus getProcessus(int id) {
        for (Processus p : autres) {
            if (p.id == id)
                return p;
        }
        return null;
    }
    private void traiterMessages() {
        while (!fileMessages.isEmpty()) {
            Message m = fileMessages.poll();

            majHorloge(m.timestamp);

            switch (m.type) {
                case REQUEST:
                    fileDemandes.add(m);
                    tick();
                    envoyer(new Message(Message.Type.REPLY, id, clock),
                            getProcessus(m.senderId));
                    break;

                case REPLY:
                    reponsesRecues.add(m.senderId);
                    break;

                case RELEASE:
                    fileDemandes.removeIf(x -> x.senderId == m.senderId);
                    break;
            }
        }
    }
    @Override
    public void run() {
        try {
            for (int i = 0; i < 3; i++) {
                Thread.sleep(500 + new Random().nextInt(1000));
                traiterMessages();
                demandeSC();
            }

            termines.incrementAndGet();

            // Continuer à répondre aux autres processus
            while (termines.get() < autres.size()) {
                traiterMessages();
                Thread.sleep(100);
            }

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}