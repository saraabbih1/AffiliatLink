# Correspondance du PDF, du code et des tests

Source : PDF de 16 pages identifié par son SHA-256 dans le plan d’intégration ; les cinq
diagrammes intégrés ont également été analysés. Les noms de classes/événements du PDF
sont indicatifs. Les tests nommés ci-dessous sont exécutables, sans test désactivé.

| US / pages | Critères et scénarios | Preuves unitaires et PostgreSQL/HTTP |
|---|---|---|
| US1 / 2–3 | Publisher ACTIVE issu du JWT, campagne ACTIVE, lien unique, doublon interdit, 201/403/409 | ParticipationServiceTest ; SecurityCurrentActorTest ; ParticipationIT (dont concurrence 201/409) |
| US1 PENDING | Nora PENDING atteint seulement la participation et reçoit 409 ; autres routes/refesh 401 ; suspendu bloqué | PendingPublisherParticipationAccessTest ; LoginServiceTest ; PendingPublisherSecurityIT ; AuthenticationRegressionIT actualisé selon accord explicite |
| US2 / 4–5 | GET public, 302/Location/aff_click_id, UUID nouveau, IP non claire, clic répété non facturable dans 10 min, 404 sans insertion | IpHasherTest ; ClickTrackingServiceTest ; TrackingServiceTest ; ClickTrackingIT (dont deux clics concurrents/une facturation) |
| US3 / 6–7 | Clic et numéro de commande, propriétaire advertiser, 30 jours, modèle compatible, 201 puis 200, 403/404/409 | PostbackRulesTest (borne exacte 30 jours) ; ConversionRegistrationServiceTest ; ConversionServiceTest ; PostbackIT (idempotence simultanée et clés séparées entre advertisers) |
| US4 / 8–9 | CPC facturable, CPL SIGNUP et CPA SALE, EN_ATTENTE, 1000/50 → 950, CPC 400+400 → 200 et événement, concurrence sur dernier 50 | BudgetServiceTest ; TrackingServiceTest ; ConversionRegistrationServiceTest ; BudgetCommissionIT (calculs, pourcentage, rollback, budget 201/409 et doublon 201/200) |
| US5 / 10–11 | Propriétaire uniquement, VALIDEE/REFUSEE avec motif, décision définitive, refus libère le montant | AffiliateRulesTest ; AffiliateDtoValidationTest ; CommissionDecisionServiceTest ; CommissionDecisionIT (400/401/403/404/409 et décisions opposées simultanées) |
| US6 / 12 | Métriques de chaque participation/campagne, clics facturables/non, conversions, gains par statut, motif conservé, pagination, isolation | PerformanceServiceTest ; PerformanceIT (3 clics, 2 conversions sur un même clic sans multiplication par jointure, 50 validés, 50 refusés, 950 disponibles, pages distinctes, étrangers 403) |
| US7 / 13 | Quota configurable par advertiser/minute ; 429, Retry-After, ProblemDetail, aucun traitement, isolation et reprise | PostbackRateLimiterTest (100 tentatives pour 5 places) ; PostbackRateLimitHttpTest (interception avant corps/service) ; RateLimitingIT (vrai JWT/DB, cinq 200 puis 429, autre advertiser, concurrence et horloge contrôlée) |
| US8 / 14–15 | BudgetEpuise → PAUSED ; pause/ENDED désactive ; suspension profile → offer → affiliate ; historique visible ; API publiques/événements | ModuleListenersTest ; CampaignBudgetStopTest ; EventSynchronizationIT (budget, suspension, pause, ENDED, remplacement, historique, ancien snapshot JPA) ; ProfileSuspendedListenerTest |
| Statut campagne autorisé | PATCH advertiser actif propriétaire ; JWT absent/invalide 401, rôle/propriété 403, absent 404, transition interdite 409 | CampaignBudgetStopTest ; CampaignServiceTest ; SecurityFilterChainTest ; EventSynchronizationIT.statusEndpointChecksJwtRoleOwnershipExistenceAndTransitions |
| Architecture | Aucun import des internes d’un autre module ; aucun cycle ; contrats racine publics | ModularityTest : ApplicationModules.of(AffiliatLinkApplication.class).verify() |
| Flyway et données | V1–V8 immuables ; V9–V13 additives, migration complète et mise à niveau sans perte | Démarrage JPA validate de tous les IT ; AffiliateMigrationIT (base V8 peuplée, données et checksums conservés, nouvelles FK fonctionnelles) ; comparaison Git des huit historiques |
| Parcours global / 16 | Participation → clic → conversion/commission → répétition → validation → dashboards | ParticipationIT + PostbackIT + CommissionDecisionIT + PerformanceIT ; dossier de démonstration Postman |

Les résultats chiffrés et la couverture finale proviennent exclusivement du build complet
consigné dans le rapport final. Les fichiers brief5-* existants décrivent la livraison
historique de sécurité ; les deux évolutions explicitement autorisées pour affiliate
(PENDING limité et PATCH propriétaire) sont précisées dans docs/security.md.
