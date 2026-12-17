# Provenance et adaptations

Référence autorisée par l’utilisatrice et son formateur : [Bouchra, develop, ef833e851de1cbe16edf524ecf8609c6b887215e](https://github.com/Bouchraelqartit/AffiliateLink/tree/ef833e851de1cbe16edf524ecf8609c6b887215e). La référence est consultée dans un clone séparé. Le dépôt principal reste `saraabbih1/AffiliatLink` et son package `ma.youcode.affiliatlink`.

## Éléments adaptés après lecture

Les types ci-dessous, lorsqu’ils sont intégrés, proviennent du chemin homologue sous `src/main/java/com/affiliateLink/` du commit de référence :

- `affiliate/entity` : Participation, Click, Conversion et Commission, avec leurs enums. Conservation des identifiants scalaires vers les autres modules ; associations JPA uniquement à l’intérieur d’affiliate.
- `affiliate/repository` : unicité des participations, recherche du dernier clic facturable, idempotence advertiser/orderId, somme engagée, verrou de décision et projections d’agrégation des performances.
- `affiliate/dto` et `affiliate/mapper` : réponses publiques et mappings MapStruct stricts ; validation explicite des montants et motifs.
- `ParticipationService`, `TrackingService`, `ConversionService` et `ConversionRegistrationService` : déroulements des fiches US1–US3. Remplacement de CurrentUserApi par le CurrentActor principal ; contrôles profile via isPublisherActive ; exceptions traduites vers le gestionnaire principal.
- `BudgetService` et `BudgetReservation` : calcul monétaire et budget dérivé sous verrou de campagne. `CommissionDecisionService` : même verrou avant décision terminale.
- `PerformanceService` : agrégations indépendantes par participation/campagne, pages stables et isolation de l’utilisateur connecté.
- `IpHasher`, `PostbackRateLimiter`, intercepteur et configuration : HMAC avec secret externe, compteur atomique par advertiser, contrôle avant le traitement. L’advice 429 doit prendre priorité sur l’advice global existant.
- Contrats publics de campagne : adaptation de `offer/api` vers la racine publique `offer` du projet principal. L’implémentation `CampaignQueryService` utilise les entités et repositories principaux.
- Tests unitaires homologues de la référence lorsqu’ils sont repris : imports, contrats, exceptions et préparation adaptés. Les tests HTTP dans `affiliate/*IT` utilisent le support JWT/Testcontainers existant du projet principal et des données jetables.

## Éléments conservés du projet principal

Le POM, les versions Boot/Modulith, les entités profile/offer/auth, le modèle refresh sessions, les DTO de login, l’émission et la validation JWT, les comptes et les règles d’accès existantes sont conservés. Seuls les accès des nouvelles routes sont ajoutés. CurrentActor reçoit une méthode publisher qui applique les mêmes contrôles de rôle et claim que sa méthode advertiser.

Les migrations de la référence ne sont pas copiées : les nouvelles migrations V9+ sont écrites pour `profile_publishers(profile_id)` et `offer_campaigns(id)`. Les migrations historiques V1–V8 restent identiques à develop. Aucune commande de nettoyage des données métier n’est requise par l’intégration.

L’événement principal `ProfileSuspended` remplace l’AdvertiserSuspended de la référence ; le traitement initial de suspension reste dans offer. Les nouveaux événements publics évitent toute dépendance de offer vers affiliate. Le statut terminal existant `ENDED` correspond à la campagne archivée du brief.

## Choix spécifiques à cette intégration

- Pas de remplacement de Spring Security ni de second système de tokens ; l’identité est celle du JWT déjà vérifié contre sa session.
- Réponses métier via BusinessRuleException (409), ResourceNotFoundException (404), ForbiddenOperationException (403) et InvalidRequestException (400), avec ProblemDetail du projet.
- Redirections non mises en cache (`Cache-Control: no-store`) pour enregistrer chaque clic.
- Pas d’adresse IP en clair, de secret embarqué ou de confiance dans X-Forwarded-For.
- Préparation des campagnes dans les tests par le service offer : le PATCH de statut historique est denyAll et ne reçoit aucune permission implicite.
- Aucune fonctionnalité du brief « production ready » (nouveau brief) n’est ajoutée.

Le journal de validation et la matrice US/tests doivent être lus avec les limites explicitement signalées, notamment le conflit entre JWT PENDING et le scénario HTTP 409.
