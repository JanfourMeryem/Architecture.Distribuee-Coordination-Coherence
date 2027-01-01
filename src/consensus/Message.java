package consensus;

record Message(Type type, int valeur, int emetteur) {
    enum Type { PROPOSE, ACCEPT, DECIDE }
}
