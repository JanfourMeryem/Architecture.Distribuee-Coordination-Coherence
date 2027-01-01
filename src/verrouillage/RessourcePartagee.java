package verrouillage;

final class RessourcePartagee {
    private int valeur;

    void incrementer(String transaction) {
        valeur++;
        System.out.printf("  %s modifie la ressource. Nouvelle valeur = %d%n", transaction, valeur);
    }

    int getValeur() {
        return valeur;
    }
}
