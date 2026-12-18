# Rapport final — AffiliateLink, module affiliate US1 à US8

Livraison du 17 décembre 2026 (UTC). Code et tests validés au commit `c9705e4` ; arbre Git `src` : `849e18578e0fe11e964af3245e2fbd575ebfd565`. Les compléments ultérieurs documentent les preuves et ajoutent un lanceur de démonstration isolée ; le code applicatif reste identique.

## Résultat

Les huit User Stories du PDF sont implémentées et validées, avec les deux adaptations de sécurité explicitement autorisées par l’utilisatrice. Le nouveau brief « production ready » n’a pas été commencé. L’intégration reste séparée de develop et main, sans fusion finale ni force push.

- [PR #21 — US1 et sécurité PENDING](https://github.com/saraabbih1/AffiliatLink/pull/21), branche `feature/US1-participation`, correctif `3328953`, brouillon.
- [PR #22 — intégration des huit US](https://github.com/saraabbih1/AffiliatLink/pull/22), branche `integration/affiliate-us1-us8`, brouillon.

## Fonctionnalités terminées

| US | Comportement livré |
|---|---|
| US1 | Participation réservée au publisher ACTIVE issu du JWT, campagne ACTIVE, lien UUID unique, unicité SQL et concurrence. Le publisher PENDING peut se connecter mais reçoit 409 sur le seul POST autorisé, sans insertion. |
| US2 | GET public /r/{code}, 302 et aff_click_id UUID imprévisible, HMAC-SHA256 de l’IP avec secret externe, un clic facturable par IP/lien dans dix minutes, répétitions enregistrées et redirigées, 404 sans insertion sur liens arrêtés. |
| US3 | Postback advertiser propriétaire, idempotence advertiser/orderId avant les autres règles, 201 puis 200, contrainte PostgreSQL et récupération après rollback concurrent, attribution de trente jours et compatibilité du modèle, 403/404/409. |
| US4 | Commissions EN_ATTENTE CPC/CPL/CPA_FIXED/CPA_PERCENT en BigDecimal, arrondi monétaire, somme engagée sous verrou campagne, aucun dépassement, conversion et commission atomiques, événement BudgetEpuise. Cas exact CPC 1000/400 et dernières 50 MAD simultanées testés. |
| US5 | Validation/refus propriétaires, motif obligatoire, décisions terminales et concurrentes, restitution par exclusion des commissions REFUSEE du montant engagé, historique conservé. |
| US6 | Agrégations séparées et paginées par participation/campagne, clics facturables/non, conversions, gains par statut, motif et historique filtré, isolation par utilisateur. Scénario 3 clics / 2 conversions / 50 validés / 950 disponibles vérifié. |
| US7 | Quota configurable par advertiser/minute, compteur atomique, interception avant validation/traitement, 429 ProblemDetail et Retry-After, isolation, cent tentatives concurrentes et reprise par horloge contrôlée. |
| US8 | Événements durables/asynchrones : budget épuisé → PAUSED → participations inactives ; suspension profile → offer → affiliate ; pause, ENDED et remplacement de campagne ; historique conservé ; frontières Modulith sans cycle. |

## Sécurité autorisée et vérifiée

L’adaptation PENDING est également livrée **dans feature/US1-participation**, séparément des autres US. LoginService conserve le mot de passe et enabled, puis autorise le publisher PENDING. La validation de session lit le compte et le statut courant via l’interface publique LoginProfileStatus ; elle ne dépend pas d’un claim de statut. L’exception ne vaut que pour POST participation. Tous les autres accès protégés et le refresh restent refusés tant que PENDING. SUSPENDED et compte désactivé restent bloqués avec un JWT déjà émis. Après activation, accès normal et rotation de refresh fonctionnent ; une preuve refusée en PENDING n’est pas consommée.

Le PATCH /api/campaigns/{id}/status a reçu l’autre autorisation explicite : advertiser actif propriétaire, identité JWT et propriété dans le service, transitions conservées, 401/403/404/409 vérifiés, événements d’arrêt conservés. Aucune autre permission n’a été élargie par ces adaptations.

Signature, claims, durée des JWT, modèle des refresh sessions, hashage des mots de passe et règles des autres endpoints restent ceux du projet principal. Le POM et ses versions ne sont pas remplacés.

## Résultats réels des tests

| Exécution complète | Unitaires | Intégration | Total réussis | Échecs | Erreurs | Ignorés |
|---|---:|---:|---:|---:|---:|---:|
| État initial develop 177451e | 158 | 42 | 200 | 0 | 0 | 0 |
| feature/US1-participation, mvn clean verify | 173 | 47 | 220 | 0 | 0 | 0 |
| Intégration finale, mvn clean verify | 260 | 77 | **337** | **0** | **0** | **0** |

**BUILD SUCCESS** pour les deux branches. Tests exécutés avec Java 17, PostgreSQL 17 et Testcontainers, vraies requêtes HTTP et vrais JWT. Aucun test désactivé ou exclu pour obtenir le résultat. Les résultats par suite sont conservés dans [validation-results.json](validation-results.json). Le [journal](validation.md) conserve aussi les exécutions progressives et la correction des attentes historiques remplacées par les permissions explicitement autorisées.

ApplicationModules.verify() : **réussi**, 1 test, zéro échec/erreur/ignoré. Les imports vers les internes auth/profile/offer sont absents du module affiliate. AffiliateMigrationIT : **réussi**, conservation des données et des huit anciens checksums lors de V8 → V13. Un ancien snapshot JPA est rechargé sous verrou après une pause concurrente, cas vérifié sur PostgreSQL.

## Couverture JaCoCo finale

| Compteur global | Couvert / total | Couverture |
|---|---:|---:|
| INSTRUCTION | 7176 / 7971 | 90,03 % |
| BRANCH | 415 / 571 | 72,68 % |
| LINE | 1676 / 1850 | 90,59 % |
| COMPLEXITY | 601 / 777 | 77,35 % |
| METHOD | 442 / 486 | 90,95 % |
| CLASS | 119 / 120 | 99,17 % |

Lignes globales : **90,59 %** (1676/1850), contre 83,27 % initialement. Couverture de la branche US1 seule : 84,06 % des lignes. Aucune nouvelle exclusion ni modification du POM JaCoCo. Le POM initial n’a pas de seuil bloquant ; les valeurs ci-dessus sont mesurées, pas un seuil supposé.

Rapports locaux : `target/surefire-reports`, `target/failsafe-reports`, `target/site/jacoco/index.html` et `target/site/jacoco/jacoco.xml`. Logs complets dans `logs/final-clean-verify.log` et, pour US1, `AffiliatLink-US1/logs/us1-pending-clean-verify.log`.

## Branches et commits

Toutes les branches du brief ont été créées et poussées, puis intégrées progressivement dans la branche d’intégration. US1 conserve une branche ciblée avec le correctif demandé ; les autres branches sont les instantanés de chaque story.

| Branche | Commit de tête lors de la validation |
|---|---|
| `integration/affiliate-us1-us8` | `c9705e4` |
| `feature/US1-participation` | `3328953` |
| `feature/US2-redirection-clics` | `701d859` |
| `feature/US3-postback` | `1d7dde5` |
| `feature/US4-commissions-budget` | `4f265df` |
| `feature/US5-validation-commissions` | `bf53d01` |
| `feature/US6-tableaux-de-bord` | `71eadb8` |
| `feature/US7-rate-limiting` | `10c7607` |
| `feature/US8-evenements-modules` | `fb54438` |
| `fix/US1-pending-participation-security` | `a4f44ad` |

Commits fonctionnels : `cc5332a` US1 ; `3328953` adaptation PENDING dans US1 ; `701d859` US2 ; `1d7dde5` US3 ; `4f265df` US4 ; `bf53d01` US5 ; `71eadb8` US6 ; `10c7607` US7 ; `60b86c2` US8 ; `fb54438` mise à jour renforcée du test historique de statut. `a4f44ad` est le correctif PENDING initial intégré, ensuite porté sur la branche US1 à la demande explicite de l’utilisatrice. Aucun historique n’a été réécrit.

## Fichiers créés et modifiés

La liste complète avec statuts A/M est dans [changed-files.txt](changed-files.txt), produite par comparaison à develop. Les principaux ensembles sont :

- Module `src/main/java/ma/youcode/affiliatlink/affiliate` : entités, repositories, projections, services, DTO/mappers, contrôleurs, HMAC, quota, configuration et listener.
- Contrats publics de campagne à la racine de offer, CampaignQueryService et événements/listeners ; verrous et contrôle de propriété dans CampaignService.
- CurrentActor/SecurityCurrentActor, LoginProfileStatus, LoginService, JwtSessionValidator, PendingPublisherParticipationAccess et implémentations profile, selon les accords de sécurité.
- Migrations additives V9, V10, V11, V12 et V13 ; configuration des secrets et quota ; tests unitaires et IT, dont mise à niveau d’une base peuplée.
- README, documentation de sécurité, endpoints, diagrammes Mermaid, guide pédagogique, démonstration, matrice d’acceptation, provenance et collection Postman.

## Préservation du projet et des données

- Package `ma.youcode.affiliatlink`, modules profile/offer/auth/common et authentification JWT/refresh conservés.
- **9/9 fichiers locaux initiaux inchangés octet par octet**, contrôlés par SHA-256, y compris les fichiers non suivis. Dossier d’origine toujours sur sa branche initiale et non remplacé.
- Stash initial `657c23f52e2ed3e323fd7d54a526a598e09c4995` conservé.
- develop : `177451e02a9d09fb9d277e705b0292ed28b7ca6e` ; main : `21cba03f90db8c7acacd1ca03532e919b21cd89d`, références initiales inchangées.
- V1–V8 et POM inchangés par rapport à develop. Aucune suppression de données de la base PostgreSQL utilisatrice et aucune réinitialisation de volume ; les écritures de validation ciblent les bases jetables Testcontainers.
- Référence autorisée analysée : [Bouchra au commit ef833e8](https://github.com/Bouchraelqartit/AffiliateLink/tree/ef833e851de1cbe16edf524ecf8609c6b887215e). Les adaptations sont identifiées dans [adaptations.md](adaptations.md), sans remplacement du projet principal ni de sa sécurité par celle de la référence.

## Documentation et limites de validation

[Matrice PDF/tests](acceptance-matrix.md), [endpoints](endpoints.md), [diagrammes](diagrams.md), [guide pédagogique](guide-pedagogique.md), [démonstration](demo.md) et [sécurité US1](us1-pending-security.md) sont livrés.

La [collection Postman](affiliate.postman_collection.json) contient **65 requêtes**, neuf dossiers (préparation + huit US), assertions HTTP et variables sans secrets réels. JSON validé contre le schéma officiel 2.1.0, assemblé depuis [postmanlabs/schemas](https://github.com/postmanlabs/schemas/tree/develop/schemas/draft-04/v2.1.0), et syntaxe JavaScript vérifiée. Elle a aussi été migrée temporairement en v3 et lintée sans erreur ni avertissement, puis **réellement exécutée par Postman CLI 1.74.0 : 65 requêtes et 76 assertions réussies, zéro échec, code de sortie 0 pour les deux phases**. Le JAR applicatif et PostgreSQL 17 sont réels ; SMTP est isolé dans Mailpit. La base de l’utilisatrice n’est pas utilisée. Le [lanceur reproductible](../../scripts/affiliate-postman-demo.cjs) prépare des comptes et des clés éphémères, exécute le quota 60 puis 5 avec redémarrage, et supprime ses propres conteneurs. Trois commissions sont conservées en fin de scénario, dont une validée et une refusée ; les deux participations sont inactives. Le cas CPC exact 1000/400 à deux IP est testé par les IT ; la collection propose 400/400 pour une démonstration locale avec un seul visiteur.

Le transport SMTP est mocké dans les tests affiliate ; le listener historique reste réel et son appel est vérifié. Le lanceur utilise un transport local Mailpit, sans mesurer la livraison vers une messagerie externe. Le quota est local à l’instance du monolithe, conformément au périmètre ; aucun travail du nouveau brief n’est ajouté.

Aucun workflow GitHub Actions n’est configuré dans ce dépôt : aucun résultat CI distant n’est revendiqué. Les preuves ci-dessus proviennent des exécutions locales contre les services isolés.

Aucun problème bloquant du module affiliate ne reste identifié après la vérification complète. La revue humaine et l’accord explicite pour la **fusion finale dans develop** restent à l’utilisatrice. Les PR sont des brouillons et ne sont pas fusionnées. Le message « kml » a autorisé la poursuite de la validation, sans être interprété comme cet accord de fusion.

Le brief affiliate précédent est complet au périmètre du PDF et des accords reçus : chaque critère est relié à du code et à des tests positifs/négatifs dans la matrice, les scénarios de concurrence et de propagation sont exécutés sur PostgreSQL, la modularité et les migrations passent, et les supports de démonstration et de débriefing sont fournis.
