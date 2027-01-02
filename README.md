# TP3 — Coordination et Cohérence dans les Systèmes Distribués

Les parties C et D complètent les simulations Java des parties A et B. Le projet conserve le dossier source `src/`. Le `pom.xml` ajoute le pilote JDBC pour la partie C et compile le projet avec Java 21.

## Prérequis et initialisation

1. Démarrer une instance locale MySQL 8.0. Dans MySQL Workbench, ouvrir et exécuter [`sql/initialiser-repliques.sql`](sql/initialiser-repliques.sql) avec un compte habilité à créer les bases et les tables. En ligne de commande, la même opération s’effectue avec `mysql -u NOM_ADMIN -p -e "source sql/initialiser-repliques.sql"` depuis la racine du dépôt. Sous Windows, utiliser `mysql.exe` depuis le dossier `bin` de MySQL s’il est absent du `PATH`.
2. Pour exécuter Java, utiliser un compte MySQL disposant de `SELECT` et `UPDATE` sur les deux tables de démonstration. Renseigner `TP3_DB_USER` et `TP3_DB_PASSWORD` dans l’environnement local. `TP3_DB_PORT` est facultatif et vaut `3306` par défaut. La connexion cible `127.0.0.1`. Garder les identifiants hors du dépôt et utiliser les deux bases uniquement pour le TP. Chaque scénario C remet le profil `id=1` à `Alice`, `alice@mail.com`, version `1` dans les deux bases.
3. Dans IntelliJ IDEA, ouvrir `pom.xml` comme projet Maven, sélectionner le JDK 21 pour le projet et attendre la synchronisation Maven. La bibliothèque MySQL est ajoutée au classpath par Maven. La compilation en terminal se fait avec `mvn package`. Si `mvn` est absent du `PATH`, choisir le Maven intégré dans IntelliJ ou lancer le fichier `plugins\maven-plugin\lib\maven3\bin\mvn.cmd` de l’installation IntelliJ.

## Classes à lancer dans IntelliJ

Les six configurations TP3 sont accessibles dans **Run → Run…** après import Maven. Pour une exécution manuelle, lancer chaque `main` avec la flèche verte. Dans **Run → Edit Configurations**, utiliser **Program arguments** pour choisir un scénario et, pour la partie C, **Environment variables** pour les identifiants JDBC locaux. Les scénarios A, B et D s’exécutent directement avec le JDK.

| Partie | Classe principale | Arguments |
| --- | --- | --- |
| C | `distributed.MainSimulation` | `tout` par défaut, ou `c1` à `c7` |
| D.1 | `verrouillage.Simulation2PL` | Aucun |
| D.2 | `consensus.SimulationConsensus` | `tout` par défaut, ou `succes`, `echec`, `aleatoire` |
| A | `LamportExclusion` | Aucun |
| B | `LamportDistributedMutex` | Aucun |

Après `mvn package`, voici les commandes PowerShell équivalentes. Pour C, fournir les variables MySQL dans le terminal avant l’exécution.

```powershell
$jdbc = Join-Path $env:USERPROFILE '.m2\repository\com\mysql\mysql-connector-j\9.7.0\mysql-connector-j-9.7.0.jar'
java -cp out/maven/classes LamportExclusion
java -cp out/maven/classes LamportDistributedMutex
java -cp "out/maven/classes;$jdbc" distributed.MainSimulation tout
java -cp out/maven/classes verrouillage.Simulation2PL
java -cp out/maven/classes consensus.SimulationConsensus tout
java -cp out/maven/classes consensus.SimulationConsensus aleatoire
```

## Résultats et compte rendu

- [Compte rendu Word](docs/Compte-rendu-TP3-Archi.Distribuee.docx) et [PDF](output/pdf/Compte-rendu-TP3-Archi.Distribuee.pdf)
- [Conformité et limites](docs/conformite.md) et [journal des exécutions](docs/resultats-console.txt)
- [Graphe des envois](docs/annexes/Messages-partie-B.pdf) et [tableau des concepts](docs/annexes/communication.md)
- [Captures des consoles IntelliJ](docs/annexes/captures/)

La partie B simule l’arrêt de P2 avec une probabilité de 100 % et un taux de perte de 0 % par défaut. Les essais complémentaires sont décrits dans l’annexe. Pour C, les identifiants doivent correspondre à l’instance locale utilisée à chaque lancement. L’instance temporaire des vérifications a été arrêtée.
