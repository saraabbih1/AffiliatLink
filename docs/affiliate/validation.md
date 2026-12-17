# Journal des validations

Les résultats ci-dessous proviennent d’exécutions réelles. Les logs locaux sont dans `logs/`, les rapports courants dans `target/`. Un lancement suivant remplace les rapports courants.

| Étape | Commande Maven (wrapper Windows) | Résultat |
|---|---|---|
| Baseline develop 177451e | clean verify | 200/200, zéro échec/erreur/ignoré ; modularité OK ; lignes JaCoCo 83,27 % |
| US1 unitaires | -o -Dtest=ParticipationServiceTest,SecurityCurrentActorTest,ModularityTest test | 13/13, zéro échec/erreur/ignoré |
| US1 PostgreSQL/HTTP JWT | -o test-compile failsafe:integration-test failsafe:verify -Dit.test=ParticipationIT | 3/3 après correction du jeu de préparation (advertiserId requis par le DTO principal) ; doublon concurrent 201/409 |

Le test PENDING métier retourne bien BusinessRuleException (409). Le test HTTP exact du scénario 1.2 reste soumis à la décision utilisateur concernant le JWT, voir le plan d’intégration.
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
