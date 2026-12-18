# Démarrage et démonstration du brief affiliate

## Démarrage

Utiliser Java 17 et Docker Desktop démarré. Depuis cette branche, reprendre les commandes
du README : fournir le mot de passe du PostgreSQL existant, une clé JWT Base64 de 32
octets au minimum et une **autre** clé `AFFILIATE_IP_HASH_SECRET_BASE64` de 32 octets au
minimum. Conserver les clés hors du dépôt et les réutiliser entre redémarrages.

```powershell
$env:AFFILIATE_PUBLIC_BASE_URL = 'http://localhost:8081'
$env:AFFILIATE_POSTBACK_MAX_PER_MINUTE = '60'
.\mvnw.cmd spring-boot:run
```

Le serveur applique V9–V13 par Flyway et valide le schéma JPA ; V1–V8 restent inchangées.
Aucune réinitialisation de base, de volume ou de données n’est nécessaire. Pour un JAR,
démarrer les services Compose existants avant de lancer `java -jar` avec les mêmes
variables. Les tests utilisent leurs propres bases PostgreSQL jetables.

## Collection Postman

Importer [affiliate.postman_collection.json](affiliate.postman_collection.json).
La collection contient un dossier de préparation puis un dossier par US. Configurer
`base_url`, `admin_email` et `admin_password` avec un compte ADMIN existant. Aucun compte
ADMIN par défaut, mot de passe réel, JWT ou secret de hashage n’est livré dans le JSON.
Les autres comptes et leur mot de passe de démonstration sont générés à l’exécution,
puis activés par l’ADMIN au moyen de la route existante. Nora reste PENDING.

Le dossier 00 crée Salma/ADVERTISER, Karim/ADVERTISER, Amine/PUBLISHER et Nora/PUBLISHER.
Les identifiants et JWT sont conservés dans les variables de collection. Pour une
nouvelle démonstration indépendante, vider `demo_suffix` dans les variables pour
générer de nouvelles adresses ; les données de la démonstration précédente restent
en base. Réexécuter uniquement les requêtes de login pour renouveler des access expirés.

Dans les réglages Postman, désactiver le suivi automatique des redirections afin de
voir le 302 et son Location. La collection indique également ce comportement par
requête. Les clics utilisent **No Auth**. Le JWT et le refresh s’utilisent séparément :
Bearer pour les routes métier ; No Auth et corps JSON pour login/refresh/logout.

## Parcours de présentation

| Étape | Action | Résultat à montrer |
|---|---|---|
| US1 | Amine rejoint la campagne CPA active de Salma | 201, profileId du JWT, code et lien uniques |
| US1 refus | Nora PENDING ; doublon Amine ; advertiser ; JWT absent | 409 ; 409 ; 403 ; 401 |
| US2 | Premier clic public puis même visiteur immédiatement | Deux 302 et deux UUID ; un seul clic facturable ; hash IP en base de test |
| US3 | Salma déclare CMD-1001 puis la renvoie | 201 puis 200 ; une conversion et une commission |
| US3 refus | Autre marque, clic inconnu, SIGNUP sur CPA | 403, 404 et 409 |
| US4 | Lire le budget et la commission | EN_ATTENTE 50 MAD ; disponible 950 MAD |
| US5 | Valider CMD-1001 ; déclarer CMD-1002 puis refuser avec motif | VALIDEE 50 ; REFUSEE 50 et motif ; disponible de nouveau 950 |
| US5 terminal | Revalider la commission refusée | 409, aucune nouvelle mutation |
| US6 | Pages publisher, advertiser et historique filtré | Deux conversions, 50 validés, refus séparé avec motif, pages et accès étrangers refusés |
| US7 | Cinq répétitions puis une sixième, quota 5 | Cinq 200, puis 429/Retry-After/ProblemDetail ; Karim reste indépendant |
| US8 budget | Épuiser CPC et ouvrir le lien ensuite | Campagne PAUSED, participation inactive, 404 |
| US8 suspension | Kenza suspend Salma ; Amine consulte son historique | Campagne CPA PAUSED, lien 404 ; commissions passées conservées |

Pour le scénario exact US6 du PDF, ajouter un troisième clic depuis une autre IP de
connexion, ou après la fenêtre de dix minutes : trois clics, dont un non facturable,
deux conversions, 50 MAD validés et 50 refusés. Les deux requêtes émises depuis le même
Postman immédiatement restent normalement dans la même fenêtre IP/lien.

La collection utilise un CPC de **400/400** pour une démonstration locale avec un seul
visiteur. Pour reproduire exactement « Sérum éclat » du PDF, créer 1000/400 et utiliser
deux IP de connexion distinctes : 400 engagés, répétition non facturable, puis 800
engagés/200 disponibles et pause. `BudgetCommissionIT` exécute ce cas exact avec les
IP réelles simulées au niveau servlet, sans accepter X-Forwarded-For du client.

Les listeners se déclenchent après commit. Pour observer les drapeaux `active` et le
statut final, rafraîchir le tableau de bord après la propagation. Un refus de commission
ne réactive pas automatiquement une ancienne participation.

## Démonstration du quota

Faire les dossiers 00 à US6 avec le quota normal 60. Dans le même terminal, arrêter le
serveur, passer `AFFILIATE_POSTBACK_MAX_PER_MINUTE` à `5` et redémarrer **en conservant
les clés existantes**. Exécuter US7 dans une minute sans autre postback. Les requêtes
répètent la commande déjà créée. Après la sixième 429, attendre la durée Retry-After
puis rejouer la première requête : elle retourne 200. Le dossier US8 ne consomme pas
le quota postback.

Les cas simultanés et les bornes temporelles se démontrent sans attente réelle par
les tests ci-dessous : aucune API de test, modification du temps du serveur ou route
de contournement n’est ajoutée au produit.

## Démonstration automatisée avec PostgreSQL isolé

```powershell
.\mvnw.cmd '-Dit.test=ParticipationIT,ClickTrackingIT,PostbackIT,BudgetCommissionIT,CommissionDecisionIT,PerformanceIT,RateLimitingIT,EventSynchronizationIT,PendingPublisherSecurityIT,AffiliateMigrationIT' verify
# Vérification complète, y compris toutes les régressions précédentes :
mvn clean verify
```

Les tests rendent reproductibles les dernières 50 MAD concurrentes (201/409), le
postback identique concurrent (201/200), les décisions concurrentes (200/409), les
cent tentatives de quota, la fenêtre de trente jours, les événements asynchrones et
la migration d’une base V8 déjà peuplée. Le transport SMTP est remplacé par un mock
dans les tests affiliate ; le listener historique et ses appels d’envoi restent testés.
La collection a des assertions HTTP et des scripts vérifiables ; son exécution manuelle
contre la base locale exige les identifiants ADMIN de l’utilisatrice.

## Exécution réelle de la collection sans toucher à la base locale

Le [lanceur](../../scripts/affiliate-postman-demo.cjs) exécute les **65 requêtes et
76 assertions** sur le JAR construit, avec PostgreSQL 17 et SMTP Mailpit jetables.
Il nécessite Java 17, Node.js, Docker Desktop et Postman CLI sur le PATH
(version utilisée : 1.74.0). Il n’ajoute aucune dépendance Maven ou npm.

```powershell
mvn clean verify
node scripts/affiliate-postman-demo.cjs
```

Le lanceur migre temporairement la collection en v3 et la lint, génère les secrets,
utilise des ports locaux libres et prépare un ADMIN uniquement dans sa base jetable.
Pour réutiliser le hashage existant, il inscrit un publisher de préparation par HTTP,
puis copie son hash vers ce compte ADMIN par SQL dans le conteneur de test.
Il exécute les dossiers 00–US6 avec quota 60, redémarre le même JAR avec quota 5
et les mêmes clés, puis exécute US7–US8. Les requêtes et leurs assertions restent
celles de la collection livrée. Chaque phase doit retourner le code de sortie zéro.

Les conteneurs créés sont étiquetés par exécution et supprimés à la fin, après
vérification de cette étiquette. Aucun volume utilisateur n’est monté. Les résultats
sans secrets se trouvent dans `logs/postman-live/<runId>/safe-result.json` ; les
logs et la copie de collection contenant les identifiants éphémères restent dans
ce répertoire ignoré par Git. `POSTMAN_CLI` permet de préciser le chemin du binaire.
Les événements de rapport Postman sont désactivés ; aucun login Postman ni envoi de
résultats vers un workspace n’est requis. L’option `--output`, qui exige un login
avec cette version, est remplacée par les compteurs de la sortie CLI et son code de sortie.

Le transport SMTP du lanceur est local à Mailpit ; cette exécution ne mesure pas
la livraison d’un email sur une messagerie externe. Les tests JUnit continuent
d’isoler le transport SMTP tout en vérifiant les appels du listener réel.

## Débriefing technique

Présenter d’abord le scénario d’une vente, puis ouvrir le diagramme des modules.
Expliquer pourquoi l’identité vient du JWT, pourquoi la propriété se vérifie dans le
service et pourquoi un test d’unicité Java ne suffit pas sous concurrence. Montrer le
verrou campagne, la contrainte SQL advertiser/orderId, le rollback et la récupération
du doublon hors transaction. Terminer par les événements et le test de modularité,
puis ouvrir JaCoCo et la matrice d’acceptation pour relier chaque preuve au brief.
