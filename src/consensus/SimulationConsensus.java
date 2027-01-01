package consensus;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;

public final class SimulationConsensus {
    private static final int NOMBRE_NOEUDS = 5;

    public static void main(String[] args) throws Exception {
        String mode = args.length == 0 ? "tout" : args[0].toLowerCase(Locale.ROOT);
        if (args.length > 1 || !mode.matches("tout|succes|echec|aleatoire")) {
            throw new IllegalArgumentException("Utilisation : SimulationConsensus [tout|succes|echec|aleatoire]");
        }
        if (mode.equals("tout") || mode.equals("succes")) {
            if (!simuler("majorité atteinte", 42, 2)) {
                throw new IllegalStateException("Trois acceptations doivent atteindre la majorité.");
            }
        }
        if (mode.equals("tout") || mode.equals("echec")) {
            if (simuler("majorité manquante", 42, 1)) {
                throw new IllegalStateException("Deux acceptations doivent rester sous la majorité.");
            }
        }
        if (mode.equals("aleatoire")) {
            simuler("votes aléatoires", ThreadLocalRandom.current().nextInt(100), -1);
        }
    }

    private static boolean simuler(String essai, int valeur, int acceptationsParmiLesAutres) throws Exception {
        System.out.printf("=== D.2 Consensus (%s) ===%n", essai);
        List<NoeudConsensus> noeuds = new ArrayList<>();
        noeuds.add(new NoeudConsensus(0, () -> true));
        for (int id = 1; id < NOMBRE_NOEUDS; id++) {
            boolean accepte = id <= acceptationsParmiLesAutres;
            BooleanSupplier decision = acceptationsParmiLesAutres < 0
                    ? () -> ThreadLocalRandom.current().nextBoolean() : () -> accepte;
            noeuds.add(new NoeudConsensus(id, decision));
        }

        NoeudConsensus leader = noeuds.getFirst();
        Message proposition = leader.proposer(valeur);
        System.out.printf("  Leader %d envoie %s(%d).%n", proposition.emetteur(), proposition.type(), proposition.valeur());

        Message voteLeader = leader.voter(proposition).orElseThrow();
        System.out.printf("  Nœud %d renvoie %s(%d).%n", voteLeader.emetteur(), voteLeader.type(), voteLeader.valeur());
        int votes = 1;
        List<NoeudConsensus> autres = noeuds.subList(1, NOMBRE_NOEUDS);
        try (var threads = Executors.newFixedThreadPool(NOMBRE_NOEUDS - 1)) {
            List<Future<Optional<Message>>> reponses = new ArrayList<>();
            for (NoeudConsensus noeud : autres) {
                reponses.add(threads.submit(() -> noeud.voter(proposition)));
            }
            for (int index = 0; index < autres.size(); index++) {
                Optional<Message> reponse = reponses.get(index).get();
                if (reponse.isPresent()) {
                    Message acceptation = reponse.get();
                    votes++;
                    System.out.printf("  Nœud %d renvoie %s(%d).%n",
                            acceptation.emetteur(), acceptation.type(), acceptation.valeur());
                } else {
                    System.out.printf("  Nœud %d rejette la proposition.%n", autres.get(index).id());
                }
            }
        }

        int majorite = noeuds.size() / 2 + 1;
        System.out.printf("  %d/%d voix. Seuil de majorité : %d.%n", votes, noeuds.size(), majorite);
        if (votes >= majorite) {
            Message decision = new Message(Message.Type.DECIDE, proposition.valeur(), leader.id());
            System.out.printf("  Le leader diffuse DECIDE(%d).%n", decision.valeur());
            for (NoeudConsensus noeud : noeuds) {
                noeud.apprendre(decision);
            }
            verifierDecisions(noeuds, OptionalInt.of(decision.valeur()));
            System.out.printf("Consensus atteint sur %d dans les cinq nœuds.%n%n", decision.valeur());
            return true;
        }
        verifierDecisions(noeuds, OptionalInt.empty());
        System.out.println("Consensus échoué. Aucune valeur choisie.\n");
        return false;
    }

    private static void verifierDecisions(List<NoeudConsensus> noeuds, OptionalInt attendue) {
        for (NoeudConsensus noeud : noeuds) {
            OptionalInt locale = noeud.valeurChoisie();
            if (!locale.equals(attendue)) {
                throw new IllegalStateException("Décision locale inattendue sur le nœud " + noeud.id());
            }
            System.out.printf("  État du nœud %d : %s.%n", noeud.id(),
                    locale.isPresent() ? "décision " + locale.getAsInt() : "aucune décision");
        }
    }
}
