# Plan d’intégration du brief affiliate — US1 à US8

## Sources et état initial

Analyse effectuée avant modification métier, le 17 décembre 2026 (UTC).

- Projet principal : `saraabbih1/AffiliatLink`, `develop` au commit `177451e02a9d09fb9d277e705b0292ed28b7ca6e` ; même SHA vérifié sur GitHub.
- Référence autorisée : [Bouchraelqartit/AffiliateLink, develop](https://github.com/Bouchraelqartit/AffiliateLink/tree/ef833e851de1cbe16edf524ecf8609c6b887215e), commit `ef833e851de1cbe16edf524ecf8609c6b887215e`.
- Brief : `affiliatelink-le-module-affiliate-les-features-6b167434e8cd0420335499.pdf`, retrouvé dans Downloads. Les 16 pages et les cinq diagrammes de séquence intégrés ont été lus. SHA-256 : `D91735D27712A4FC16A27A2B579A78BD35F10A831E8CA004CC2234EF1D36B21A`.
- Le PDF « production-ready-features » concerne le nouveau brief : hors périmètre, non utilisé.
- Worktree initial sur `feature/SEC-10-role-authorization`, cinq fichiers suivis modifiés et quatre fichiers non suivis dans auth. Aucun n’est déplacé, staché, écrasé ou commité. Empreintes conservées hors dépôt pour comparaison finale.
- Stash existant : `657c23f52e2ed3e323fd7d54a526a598e09c4995`, conservé.
- Intégration dans un worktree séparé `AffiliatLink-affiliate`, branche `integration/affiliate-us1-us8`, créée depuis develop. Ni main ni develop ne seront fusionnées sans demande explicite.

## Vérification initiale réelle

`./mvnw.cmd clean verify` : BUILD SUCCESS, 158 tests Surefire + 42 Failsafe = 200 tests ; zéro échec, erreur ou ignoré. Testcontainers PostgreSQL 17. `ModularityTest` réussi. JaCoCo global : 906/1088 lignes (83,27 %), 3845/4679 instructions (82,18 %), 194/326 branches (59,51 %). Durée Maven : 19 min 01 s. Les huit migrations existantes sont V1 à V8. Aucun seuil JaCoCo bloquant n’existe dans le POM principal ; ne pas importer les exclusions ni le seuil du projet de référence.

## Comparaison des architectures

| Sujet | Projet principal | Référence | Intégration prévue |
|---|---|---|---|
| Package | ma.youcode.affiliatlink | com.affiliateLink | Conserver le principal |
| Plateforme | Boot 4.1.1, Modulith 2.1.1, Java 17 | Boot 4.0.8, Modulith 2.0.8, Java 17 | Aucun remplacement de POM |
| Identité | CurrentActor, JWT validé contre refresh session et compte actif | CurrentUserApi et autre modèle auth | Étendre CurrentActor pour le publisher ; conserver signature, validation et rotation JWT |
| Modules | common, auth, profile, offer ; aucun affiliate | affiliate présent | Ajouter affiliate et ses frontières explicites |
| API offer | OfferApi/CampaignView à la racine | offer.api nommé api, CampaignApi | Ajouter les contrats de campagne à la racine publique de offer |
| Profil | ProfileApi, ProfileSuspended | profile.api, AdvertiserSuspended | Réutiliser ProfileSuspended et ajouter isPublisherActive |
| SQL | offer_campaigns, profile_publishers(profile_id) ; V7/V8 réservées à auth | campaigns, profile_publishers(id) ; affiliate dès V5 | Nouvelles migrations V9+, clés étrangères adaptées, aucun SQL historique copié |
| Erreurs | BusinessRuleException, ForbiddenOperationException, ProblemDetail central | BusinessConflictException, AccessDeniedException | Utiliser les exceptions principales et advice 429 prioritaire |
| Budget | budget total dans Campaign, pas de commissions | agrégation des commissions non refusées sous verrou campagne | Même invariant, API publique transactionnelle, aucune entité offer importée par affiliate |
| Arrêts | suspension advertiser déjà asynchrone | événements arrêt campagne et budget | Compléter les événements de pause, fin et remplacement, conserver l’historique |

## Ordre et critères d’intégration

Chaque branche part de l’intégration précédente, reçoit des commits limités à la story et est fusionnée uniquement dans la branche d’intégration. Une story peut introduire les contrats nécessaires à la suivante, sans déclarer celle-ci terminée.

| Branche | Implémentation | Vérification attendue |
|---|---|---|
| feature/US1-participation | Identité publisher, éligibilité, campagne active sous verrou, unicité SQL publisher/campagne et code, réponse 201 ; V9 | Mockito règles et refus, PostgreSQL unicité/concurrence, JWT réel |
| feature/US2-redirection-clics | GET public /r/{code}, UUID clic, HMAC-SHA256 avec secret externe, fenêtre 10 min, 302 avec aff_click_id ; V10 | 404 sans insertion, IP jamais en clair, clics répétés et concurrents, borne 10 min |
| feature/US3-postback | Propriétaire issu du JWT, idempotence advertiser/orderId avant les règles, fenêtre 30 jours, compatibilité ; V11 | 201 puis 200, 403/404/409, doublon concurrent, rollback transactionnel |
| feature/US4-commissions-budget | Commission EN_ATTENTE, CPC/CPL/CPA_FIXED/CPA_PERCENT, BigDecimal/HALF_UP, budget engagé = attente + validé ; V12 | 1000/50 -> 950, CPC 400+400 -> 200 et événement, dernière commission concurrente 201/409 |
| feature/US5-validation-commissions | Décisions propriétaires, motif obligatoire, statuts terminaux, refus exclu du budget sous même verrou ; V13 | 200, 400 motif, 403 rôle/propriété, 409 décision répétée et décisions concurrentes |
| feature/US6-tableaux-de-bord | Agrégations séparées par groupe pour éviter multiplications, pages bornées et stables, historique/motif | 3 clics, 1 non facturable, 2 conversions, 50 validés et 950 disponibles ; isolation de chaque rôle |
| feature/US7-rate-limiting | Intercepteur avant validation du corps, compteur atomique par advertiser/minute, configuration, 429 ProblemDetail et Retry-After | Cinq répétitions idempotentes, sixième refusée avant service, autre advertiser indépendant, reprise via horloge contrôlée, concurrence |
| feature/US8-evenements-modules | BudgetEpuise dans common, CampaignStopped dans offer ; listeners Modulith durables/asynchrones, désactivation participations, suspension existante | Budget, pause, ENDED, remplacement d’une campagne active, suspension et historique ; ApplicationModules.verify() |

## Décisions et points à confirmer

- Les contrats à la racine des modules sont déjà publics en Modulith. Une NamedInterface supplémentaire n’est donc pas nécessaire. affiliate dépend de common, profile et offer ; offer ne dépend jamais de affiliate ; BudgetEpuise réside dans common pour éviter un cycle.
- Le montant engagé est dérivé des commissions EN_ATTENTE et VALIDEE. Un refus libère le montant par changement de statut dans la même transaction, sans compteur redondant.
- Ordre des verrous : campagne avant participation ou commission. Les changements de statut offer prennent d’abord le verrou de l’offre, puis les campagnes ; tous les débits et décisions de commissions partagent le verrou campagne.
- Une répétition advertiser/orderId retourne la conversion existante avant les contrôles d’âge et de budget. Une violation d’unicité concurrente est récupérée hors transaction annulée.
- La fenêtre de déduplication est strictement inférieure à dix minutes ; exactement dix minutes autorise un clic facturable. Exactement trente jours reste attribuable.
- Arrondi monétaire HALF_UP à deux décimales pour le CPA_PERCENT déjà présent dans le modèle principal. Zéro est accepté si le pourcentage autorisé produit zéro. Pas de réactivation automatique d’une campagne/participation après refus : non demandée par le brief.
- L’IP est celle de la connexion servlet ; les en-têtes X-Forwarded-For fournis par le client ne sont pas utilisés.
- Le compteur US7 est local à une instance, ce qui correspond au monolithe demandé ; aucune fonctionnalité du nouveau brief ne sera ajoutée.
- **Question ouverte signalée à l’utilisateur :** le scénario 1.2 attend 409 pour PENDING, mais le JWT existant refuse ces comptes avec 401 avant le métier. Aucune modification de ce comportement sans réponse explicite ; règle métier 409 testable séparément.
- Le PATCH historique de statut campagne est actuellement refusé par SecurityConfig (denyAll), y compris aux advertisers. Sa politique ne sera pas élargie implicitement ; les tests d’événements peuvent appeler le service offer pour préparer/arrêter les campagnes, et la documentation doit expliquer cette limite.

## Décisions complémentaires de l’utilisatrice

L’utilisatrice autorise l’exception de validation JWT uniquement pour un publisher PENDING
sur POST participation ; SUSPENDED et toutes les autres routes restent bloqués. Le login
actuel refuse PENDING : une demande d’accord distincte a donc été envoyée avant toute
modification de l’authentification ou de l’émission des jetons.

Accord complémentaire reçu : le login PENDING publisher est autorisé avec le même JWT
et une session existante du modèle principal. Seul POST participation accepte ce JWT
tant que le profil reste PENDING ; le refresh reste interdit. Signature, claims, rôle,
session, expiration et statut SUSPENDED gardent leurs contrôles. Aucun jeton spécial,
aucun second mécanisme d’authentification et aucun contournement global de statut.

L’utilisatrice autorise également PATCH /api/campaigns/{id}/status uniquement à
l’advertiser actif propriétaire, avec identité JWT et contrôle de propriété dans le
service : 401 sans JWT valide, 403 mauvais rôle/propriétaire, 404 campagne absente,
409 transition interdite. Les transitions et événements sont conservés. Cette décision
remplace le maintien du denyAll de cette route envisagé ci-dessus.

## Livraison et contrôles finaux

Ajouter une collection Postman, un guide de démonstration, les diagrammes classes/modules, les endpoints et le guide pédagogique. Tracer les adaptations par fichiers et commit source. Exécuter clean verify complet sans désactiver les tests, mesurer JaCoCo et rapporter les résultats réels, vérifier les empreintes V1–V8 et le worktree d’origine, pousser sans force puis préparer une PR vers develop sans fusion. Tout écart d’acceptation non résolu doit être indiqué ; ne pas certifier une conformité intégrale fictive.
