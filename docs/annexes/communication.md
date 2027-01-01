# Partie B — Communication dans une architecture distribuée

Les exemples relient les notions du cours à la simulation. Les mesures et les traces sont disponibles dans le [journal des exécutions](../resultats-console.txt).

| Concept | Rôle | Exemple et limite dans le TP |
| --- | --- | --- |
| Processus et concurrence | Plusieurs acteurs progressent indépendamment. | Un thread Java représente chaque processus. Les demandes peuvent se chevaucher. |
| Canal et adressage | L’émetteur désigne un destinataire. Une diffusion envoie un message à chaque pair. | En B, chaque couple source-destination possède sa propre file d’exécution. |
| Asynchronisme et latence | L’envoi et la réception se produisent à des instants différents. | En B, le délai tiré est de 300 à 799 ms. La file du canal peut allonger l’attente. |
| Ordre FIFO | Un lien conserve l’ordre d’envoi de ses messages. | Un seul exécutant traite chaque lien. Les messages de sources différentes peuvent arriver dans un autre ordre. |
| Causalité et horloge de Lamport | Un événement local incrémente l’horloge. À réception, le compteur devient le maximum des deux horloges plus un. | Dans l’essai à deux processus, P2 reçoit une demande datée 1, passe de 0 à 2 puis envoie sa réponse à 3. |
| Ordre total et file locale | Le couple (horodatage, identifiant) départage les requêtes simultanées. | Trois demandes datées 1 donnent la priorité à P1, puis P2 et P3. Une date logique exprime un ordre, sans indiquer une durée. |
| REQUEST | Annonce une demande d’accès à la section critique. | Chaque pair ajoute la demande à sa file. |
| REPLY | Confirme la réception de la demande. | Le demandeur attend les réponses des pairs actifs et la première place dans sa file. |
| RELEASE | Indique la fin de l’accès et libère la place dans les files. | L’essai à deux processus finit avec une file vide chez P2. |
| Exclusion mutuelle | Empêche deux accès simultanés à la ressource partagée. | Les neuf entrées observées en B sont chacune suivies d’une sortie avant l’entrée suivante. |
| Perte et progression | Un message absent peut empêcher un processus de progresser. | La perte d’une réponse a laissé P1 en attente pendant les trois secondes du test. |
| Panne et disponibilité | Le groupe adapte ses échanges aux participants actifs. | P2 s’arrête entre deux accès. Les autres lisent son état partagé en mémoire. Une panne brutale exigerait un mécanisme de détection. |
| Coût des échanges | Chaque envoi à un destinataire compte une fois, même si le message est perdu. | À trois accès par processus, les mesures sans panne ni perte suivent 9n(n−1). |
| Temps d’attente | Le temps physique mesure la durée entre la demande et l’autorisation. | La moyenne par processus divise le cumul des attentes par le nombre d’accès obtenus. |
| Réplication et cohérence | Les copies d’une donnée convergent après propagation. | En C, B a servi une ancienne version pendant l’attente de la copie. |
| Verrouillage et consensus | Le verrou règle l’accès à une ressource. Le consensus fixe une décision collective. | En D, deux transactions partagent un verrou et cinq nœuds votent sur une valeur. |

## Mesures du trafic

| Processus | Accès par processus | Accès au total | Messages envoyés |
| ---: | ---: | ---: | ---: |
| 2 | 3 | 6 | 18 |
| 3 | 3 | 9 | 54 |
| 4 | 3 | 12 | 108 |
| 5 | 3 | 15 | 180 |
| 6 | 3 | 18 | 270 |

Le [graphe](Messages-partie-B.pdf) repose sur cinq essais complémentaires en ligne de commande. Un programme de mesure externe a lancé les processus de la partie B avec le canal d’origine, en appelant trois fois la demande d’accès par processus. Chaque accès produit trois messages par pair. Le nombre total augmente donc de façon quadratique pour une charge fixe par processus.

Le lancement standard dans IntelliJ dure environ vingt secondes et inclut la panne de P2. Il a produit 46 envois pour neuf accès. La variante à 0 % de panne, compilée sur une copie, a produit 60 envois pour dix accès. La durée fixe fait varier le nombre d’accès. Le graphe utilise une charge fixe pour rendre les effectifs comparables.
