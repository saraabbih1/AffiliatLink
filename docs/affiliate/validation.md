# Journal des validations

Les résultats ci-dessous proviennent d’exécutions réelles. Les logs locaux sont dans `logs/`, les rapports courants dans `target/`. Un lancement suivant remplace les rapports courants.

| Étape | Commande Maven (wrapper Windows) | Résultat |
|---|---|---|
| Baseline develop 177451e | clean verify | 200/200, zéro échec/erreur/ignoré ; modularité OK ; lignes JaCoCo 83,27 % |
| US1 unitaires | -o -Dtest=ParticipationServiceTest,SecurityCurrentActorTest,ModularityTest test | 13/13, zéro échec/erreur/ignoré |
| US1 PostgreSQL/HTTP JWT | -o test-compile failsafe:integration-test failsafe:verify -Dit.test=ParticipationIT | 3/3 après correction du jeu de préparation (advertiserId requis par le DTO principal) ; doublon concurrent 201/409 |
| US2 unitaires | -o -Dtest=IpHasherTest,ClickTrackingServiceTest,SecurityCurrentActorTest,ModularityTest test | 23/23 ; zéro échec/erreur/ignoré |
| US2 PostgreSQL/HTTP | -o test-compile failsafe:integration-test failsafe:verify -Dit.test=ClickTrackingIT | 3/3 ; deux clics concurrents, une seule facturation ; répétition 302, UUID distincts et IP hachée |
| US3 unitaires | -o -Dtest=ConversionServiceTest,PostbackRulesTest,ModularityTest test | 5/5 ; idempotence prioritaire, borne exacte trente jours, modularité |
| US3 PostgreSQL/HTTP JWT | -o test-compile failsafe:integration-test failsafe:verify -Dit.test=PostbackIT | 4/4 ; doublon simultané 201/200, 403/404/409, isolement des numéros de commande |
| US4 unitaires | -o -Dtest=BudgetServiceTest,ConversionRegistrationServiceTest,TrackingServiceTest,ClickTrackingServiceTest,PostbackRulesTest,ModularityTest test | 30/30 ; calculs, arrondis, événement et atomicité |
| US4 PostgreSQL/HTTP | -o test-compile failsafe:integration-test failsafe:verify -Dit.test=BudgetCommissionIT,PostbackIT | 12/12 ; dernières 50 MAD concurrentes 201/409 ; doublon sur dernier budget 201/200 ; rollback CPC ; pourcentage absent 400 |
| Complément US1 PENDING autorisé | unitaires auth ciblés puis PendingPublisherSecurityIT,AuthenticationRegressionIT,SecurityIT,LogoutIT | 40 unitaires + 14 intégrations réussis ; login limité, participation 409/201, autres routes 401, refresh PENDING 401, suspension 401 ; régression actualisée selon accord utilisateur |
| US5 unitaires | -o -Dtest=CommissionDecisionServiceTest,AffiliateRulesTest,AffiliateDtoValidationTest,ModularityTest test | 28/28 ; décisions finales, motifs et ordre des verrous |
| US5 PostgreSQL/HTTP | -o test-compile failsafe:integration-test failsafe:verify -Dit.test=CommissionDecisionIT | 3/3 ; restitution, 400/401/403/404/409 ; décisions opposées concurrentes 200/409 |
| US6 unitaires | -o -Dtest=PerformanceServiceTest,ModularityTest test | 7/7 ; agrégations par statut, isolation et bornes de pagination |
| US6 PostgreSQL/HTTP | -o test-compile failsafe:integration-test failsafe:verify -Dit.test=PerformanceIT | 2/2 ; 3 clics, 2 conversions, 50 validés/50 refusés/950 disponibles, pages stables, accès étrangers 403, entrées invalides 400 |
| US7 unitaires | -o -Dtest=PostbackRateLimiterTest,PostbackRateLimitHttpTest,ModularityTest test | 8/8 ; 100 appels concurrents, isolation advertiser, reprise et 429 avant validation |
| US7 PostgreSQL/HTTP | -o test-compile failsafe:integration-test failsafe:verify -Dit.test=RateLimitingIT | 2/2 ; cinq 200 puis 429/Retry-After/ProblemDetail, autre marque indépendante, reprise par horloge et concurrence |
| US8 unitaires | -o -Dtest=ModuleListenersTest,CampaignBudgetStopTest,CampaignServiceTest,ProfileSuspendedListenerTest,SecurityFilterChainTest,ModularityTest test | 36/36 ; événements, verrous, rôle/propriété et transitions |
| US8 PostgreSQL/HTTP et migration | -o test-compile failsafe:integration-test failsafe:verify -Dit.test=EventSynchronizationIT,AffiliateMigrationIT,ParticipationIT,ClickTrackingIT,BudgetCommissionIT | 22/22 ; conservation V8, événements et régressions |
| US8 notification isolée | -o test-compile failsafe:integration-test failsafe:verify -Dit.test=EventSynchronizationIT | 7/7 ; listener historique réel, transport SMTP mocké et appel vérifié |
| Branche feature/US1-participation seule | mvn clean verify | 220/220 (173 unitaires, 47 intégrations), zéro échec/erreur/ignoré ; commit 3328953 ; PENDING, activation, refresh, suspension, mauvais mot de passe et compte désactivé |
| Intégration finale après US1 ciblée | mvn clean verify | **337/337** (260 unitaires, 77 intégrations), zéro échec/erreur/ignoré ; modularité OK ; JaCoCo lignes **90,59 %**, instructions 90,03 %, branches 72,68 % |

Le conflit PENDING initial est résolu avec l’accord explicite de l’utilisatrice : login limité, participation HTTP 409, autres routes et refresh 401. PendingPublisherSecurityIT vérifie également activation, rôle, JWT absent/invalide et suspension.

La première exécution US8 rencontrait un transport SMTP local absent après un build vert. Les tests affiliate isolent désormais uniquement ce transport et vérifient son appel, en conservant les listeners réels. Aucun test métier ni contrôle architectural n’est désactivé. La livraison SMTP réelle n’est pas mesurée par ces tests.

Premier `mvn clean verify` global : 260 unitaires réussis, 76 intégrations dont une
ancienne attente 403 désormais remplacée par l’autorisation propriétaire explicitement
demandée (réponse réelle 204). Le test CampaignCreationOwnershipIT est conservé et
renforcé : autre advertiser 403 sans mutation, propriétaire 204, transition répétée 409.
La suite complète relancée après cet alignement est verte, puis les tests US1 renforcés
ont été validés sur leur branche et dans la dernière vérification globale à 337 tests.
Aucun test n’est exclu. Les preuves finales sont dans final-report.md et validation-results.json.
