package consensus;

import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.BooleanSupplier;

final class NoeudConsensus {
    private final int id;
    private final BooleanSupplier accepte;
    private Message propositionRecue;
    private OptionalInt valeurChoisie = OptionalInt.empty();

    NoeudConsensus(int id, BooleanSupplier accepte) {
        this.id = id;
        this.accepte = accepte;
    }

    int id() {
        return id;
    }

    Message proposer(int valeur) {
        if (id != 0) {
            throw new IllegalStateException("Seul le nœud 0 peut proposer dans cette simulation.");
        }
        return new Message(Message.Type.PROPOSE, valeur, id);
    }

    Optional<Message> voter(Message proposition) {
        if (proposition.type() != Message.Type.PROPOSE || proposition.emetteur() != 0) {
            throw new IllegalArgumentException("Proposition attendue du nœud 0.");
        }
        if (propositionRecue != null) {
            throw new IllegalStateException("Ce nœud participe à un seul tour.");
        }
        propositionRecue = proposition;
        if (accepte.getAsBoolean()) {
            return Optional.of(new Message(Message.Type.ACCEPT, proposition.valeur(), id));
        }
        return Optional.empty();
    }

    void apprendre(Message decision) {
        if (decision.type() != Message.Type.DECIDE || decision.emetteur() != 0 || propositionRecue == null
                || decision.valeur() != propositionRecue.valeur()) {
            throw new IllegalArgumentException("Décision du leader attendue sur la proposition reçue.");
        }
        valeurChoisie = OptionalInt.of(decision.valeur());
    }

    OptionalInt valeurChoisie() {
        return valeurChoisie;
    }
}
