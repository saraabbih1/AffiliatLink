# Conformité au Brief 5 officiel — preuves et limites

Référence : [brief reçu](brief5-official.md), revue du 6 décembre 2026 sur develop du
dépôt `saraabbih1/AffiliatLink`. « Vérifié » signifie observé par les tests cités, avec
leur portée ci-dessous ; cela ne vaut pas acceptation orale ou juridique du projet.

## Exigences et preuves

| Exigence | Code / livrable | Preuve reproductible | État |
|---|---|---|---|
| Stories et critères inscription/login/refresh/logout/rôles/propriété | [Propositions Jira](brief5-jira-review.md) ; tickets SEC relus | Revue des 26 tickets, origine et divergences explicites | Propositions prêtes ; Jira inchangé sur demande, validation humaine restante |
| Diagramme conforme au modèle existant | [Diagramme Mermaid](security.md#modèle-et-cycle-de-vie) : AuthAccount Long, RefreshSession Long, profileId, Offer, Campaign et CurrentActor | Entités auth et offer ; ModularityTest | Diagramme préparé, revue humaine restante |
| Inscription transactionnelle, rôle imposé, profil PENDING, pas de token ni hash dans le JSON | [ProfileService](../src/main/java/ma/youcode/affiliatlink/profile/services/ProfileService.java), [AuthAccountService](../src/main/java/ma/youcode/affiliatlink/auth/AuthAccountService.java) | AuthAccountServiceTest ; ProfileServiceTest ; AuthenticationRegressionIT : inscription des deux rôles, invalides/doublon, rollback réel | Vérifié ; PR #9 et #15, tests ajoutés #18 |
| Mot de passe haché | [PasswordConfig](../src/main/java/ma/youcode/affiliatlink/auth/config/PasswordConfig.java) : PBKDF2 Spring v5.8 | AuthAccountServiceTest.registrationHashesPasswordAndBindsTheRouteRoleAndProfile ; passwords.matches réel dans l'IT | Vérifié ; pas de BCrypt imposé par un autre dépôt |
| Login actif ; non actif refusé sans token | [LoginService](../src/main/java/ma/youcode/affiliatlink/auth/service/LoginService.java) | LoginServiceTest ; AuthenticationRegressionIT : PENDING, mauvais mot de passe, disabled ; SecurityIT : profil suspendu | Vérifié ; #10, #13, #15, #18 |
| Access JWT court, signature et expiration contrôlées | [AccessTokenService](../src/main/java/ma/youcode/affiliatlink/auth/service/AccessTokenService.java), [JwtConfig](../src/main/java/ma/youcode/affiliatlink/auth/config/JwtConfig.java) : HS256, 900 s | AccessTokenServiceTest : vraie signature et durée ; JwtConfigTest : vraie vérification et claims, exp/nbf ; SecurityIT : refus HTTP | Vérifié ; #10, #13, #18 |
| État courant session/compte/profil contrôlé, identité cohérente | [JwtSessionValidator](../src/main/java/ma/youcode/affiliatlink/auth/service/JwtSessionValidator.java) | JwtSessionValidatorTest ; SecurityIT ; AuthenticationRegressionIT.expiredDatabaseSessionRejectsRefreshAndStillFreshAccess | Vérifié ; #13, #15, #18 |
| Renouvellement et refus expiré/révoqué/consommé | [RefreshTokenService](../src/main/java/ma/youcode/affiliatlink/auth/service/RefreshTokenService.java) : empreinte du refresh opaque, verrou et transaction | RefreshTokenServiceTest ; AuthenticationRegressionIT : rotation, rejeu, deux appels concurrents ; LogoutIT | Vérifié ; #11, #12, #15, #18. Rotation renouvelle actuellement les 7 jours, sans limite absolue distincte |
| Prolongation automatique pendant l'utilisation | Endpoint refresh serveur ; [intégration client documentée](client-refresh.md), aucun client dans ce dépôt | SecurityDemoIT : refresh200, nouvel access200, ancien refresh401 | Périmètre API seul confirmé : renouvellement API testé, automatisation client documentée. Interface automatique à confirmer avec le formateur si exigée |
| Déconnexion | RefreshTokenService.logout ; route publique prouvée par refresh | LogoutIT : 204/idempotence, access et refresh révoqués 401, autre connexion préservée ; SecurityDemoIT | Vérifié ; #12, #18 |
| Routes protégées sans access valide refusées | [SecurityConfig](../src/main/java/ma/youcode/affiliatlink/auth/config/SecurityConfig.java), refus par défaut | SecurityIT + OfferOwnershipIT + CampaignCreationOwnershipIT ; SecurityFilterChainTest | Vérifié pour la matrice locale testée ; endpoints publics d'inscription/auth intentionnels |
| Rôles, suspension réservée à ADMIN | SecurityConfig ; [matrice documentée](security.md#matrice-appliquée-dans-le-code) | SecurityIT et AdminProfileControllerIT : 401/403/204, absence de modification refusée ; tranche SecurityFilterChainTest | Vérifié ; #13, #18. Le statut d'une campagne est une permission distincte non attribuée |
| PUT offre propriétaire uniquement | [OfferService](../src/main/java/ma/youcode/affiliatlink/offer/service/OfferService.java) contrôle avant mapper/tags/save ; CurrentActor dans common | OfferOwnershipIT.ownerMayUpdateButAnotherAdvertiserCannotMutateOfferOrTags ; SecurityCurrentActorTest différencie accountId/profileId | Propriétaire 200, autre 403, offre/tags inchangés ; #14 |
| POST offre sans usurpation advertiserId | OfferService.create impose l'identité ; DTO garde le champ existant requis et positif | OfferOwnershipIT.creationCannotAssignOfferToTheAdvertiserSuppliedByClient | 201, propriétaire authentifié en JSON et base ; #14. Retirer/rendre facultatif le champ serait un autre contrat |
| Incident client : POST campagne sur son offre seulement | [CampaignService.createCampaign](../src/main/java/ma/youcode/affiliatlink/offer/service/CampaignService.java), après lockOffer et avant validation/mapping/persistance | CampaignServiceTest.shouldRejectForeignOfferBeforeValidationMappingOrPersistence ; CampaignCreationOwnershipIT, deux advertisers réels | Propriétaire 201 ; autre 403, aucun insert et offre inchangée ; #17 |
| Modification et statut des campagnes | Refus HTTP par défaut ; aucune permission nouvelle | CampaignCreationOwnershipIT.advertiserCreatesCampaignForOwnOfferAndStatusWritesRemainDenied : PATCH 403 et DRAFT conservé | À confirmer explicitement, hors ajout de droits |
| Chaîne exacte / trajet autorisé / 401 / 403 | [Deux schémas et explication](security.md#chaîne-de-sécurité-et-refus) | SecurityFilterChainTest + capture du FilterChainProxy réel par SecurityDemoIT | Liste et position du filtre vérifiées ; explication sans support à évaluer oralement |
| Tests unitaires et exceptions | [Inventaire ci-dessous](#tests-unitaires-nommés) | Surefire, Failsafe, crypto réelle et assertions d'absence d'appel après refus | Lacunes unitaires comblées dans #18 ; les IT ne sont pas annoncés comme unitaires |
| Spring Modulith | Contrats CurrentActor, LoginProfileStatus, ProfileApi ; package-info | ModularityTest vérifie cycles, imports internes et dépendances ; ProfileModuleIT | Vérifié dans chaque clean verify |
| Erreurs au même format | SecurityConfig pour filtres ; GlobalExceptionHandler pour métier | Assertions application/problem+json, status/title/detail dans SecurityIT et les tests de propriété | Vérifié, refus génériques sans exception JWT dans le corps |
| Pas de secret dans le code courant | Variables AUTH_JWT_SECRET / DB_PASSWORD obligatoires ; .env ignorés ; fixtures aléatoires | ExternalSecretsConfigurationTest ; revue du diff ; compose config --quiet | Corrigé #19. Ancienne valeur de développement encore dans l'historique Git, non réécrit ; ne pas conclure « historique purgé » |
| Absence de données personnelles dans les logs applicatifs testés | DTO sensibles REDACTED ; erreurs SQL détaillées désactivées | SensitiveDtoTest, ProfileResponsePrivacyTest, PrivacyLoggingIT avec capture DEBUG et doublon SQL | Scénarios testés conformes ; pas de certification globale de conformité à la loi 09-08 ni d'audit de tous les systèmes externes |
| CT3N2 : attendu/obtenu/repro avant correction | PR #14 et #17 : propriétaire bloqué 403 ; garde métier absente. #19 : diagnostics/divulgation | Échecs reproduits avant correction et assertions finales ; descriptions des PR | Documenté pour les bugs corrigés |
| CT4N2 : sources README et PR | [README](../README.md#sources-et-décisions-de-sécurité) ; sources dans #17/#18/#19 et ajout de revue daté aux #9–#16 | Descriptions GitHub relues après complément ; aucun résultat historique réécrit | Vérifié lors de cette revue |
| CT6N3 / livrables de soutenance | [Plan chronométré](demo.md) : 5/10/10/10 min ; commande rejouable | SecurityDemoIT exécute login/JWT/401/403/refresh/logout, valeurs masquées | Préparé et testé côté serveur ; présentation orale, entretien et acceptation restent humains |
| Une branche et PR par story/ajout | [Historique des PR](brief5-validation.md#livraison-par-pr) | Chaque ajout part du dernier origin/develop après merge/fetch/vérification d'ascendance | #17, #18, #19 successifs ; PR documentation/démo distincte |

## Tests unitaires nommés

Les classes ci-dessous ajoutées dans #18 totalisent **58 cas unitaires**, y compris les
invocations paramétrées. Le reste des tests unitaires métier préexistants reste exécuté.
Les chemins sont sous `src/test/java/ma/youcode/affiliatlink/`.

| Sujet | Classe / méthodes significatives | Cas #18 |
|---|---|---:|
| Inscription | `auth/AuthAccountServiceTest` : `registrationHashesPasswordAndBindsTheRouteRoleAndProfile`, `encoderFailureDoesNotPersistAnAccount`, `persistenceFailureIsPropagatedToTheRegistrationTransaction` | 4 |
| Login | `auth/service/LoginServiceTest` : `correctCredentialsAndActiveProfileAuthenticate`, `enabledAdminCanAuthenticateWithoutCommercialProfile`, `pendingOrSuspendedProfileCannotAuthenticate`, `disabledAccountIsRefusedBeforeProfileLookup`, `commercialAccountWithoutProfileIsRefused`, `wrongPasswordIsRefusedWithoutCheckingProfile`, `unknownAccountUsesDummyHashAndSameGenericRefusal` | 9 |
| Émission access | `auth/service/AccessTokenServiceTest` : `issuedAccessIsSignedAndCarriesSeparateAccountProfileAndSessionIds`, `adminAccessDoesNotInventACommercialProfile`, `shortOrMalformedSigningKeysAreRefused` | 3 |
| Validation cryptographique/claims | `auth/config/JwtConfigTest` : `validSignatureAndClaimsReachTheSessionValidator`, `badClaimsAreRefusedBeforeAnySessionLookup` (9 variantes), `wrongSignatureAndDisallowedAlgorithmAreRefused`, `revokedSessionRefusalIsNotBypassedByValidCryptography` | 12 |
| Validation d'état/identité | `auth/service/JwtSessionValidatorTest` : `matchingUsableSessionAccountRoleAndProfileAreAccepted`, `malformedIdentityIsRefusedWithoutDatabaseLookup`, `unusableOrForeignSessionIsRefusedBeforeAccountLookup`, `missingAccountIsRefused`, `inactiveAccountIsRefused`, `changedRoleOrProfileCannotReuseOldIdentityClaims` | 12 |
| Refresh/logout | `auth/service/RefreshTokenServiceTest` : `refreshGenerationPersistsOnlyDigestWithSevenDayExpiration`, `malformedProofIsRejectedBeforeDatabaseLookup`, `unknownExpiredOrRevokedRefreshIsRejected`, `inactiveAccountDoesNotConsumeRefreshOrIssueTokens`, `rotationRevokesOldRowAndUsesReplacementSessionForNewAccess`, `logoutRevokesKnownProofAndRepeatingItIsIdempotent` | 10 |
| Autorisation métier | `auth/SecurityCurrentActorTest` : `ownerUsesProfileIdNotAccountSubject`, `anotherRoleCannotWriteEvenWithMatchingProfileId`, `missingAuthenticationCannotSupplyAnActor`, `unauthenticatedTokenCannotSupplyAnActor`, `nonPositiveProfileIdIsRefused`, `malformedProfileClaimIsRefused` | 8 |

`offer/service/CampaignServiceTest` ajoute dans #17 deux cas unitaires de propriété :
`shouldRejectForeignOfferBeforeValidationMappingOrPersistence` et
`shouldCreateCampaignAfterConfirmingOfferOwnership`. Le test de refus vérifie l'absence
d'interactions avec validation de profil, mapper, repository de campagne et événements.

`auth/config/SecurityFilterChainTest` ajoute **22 cas de tranche MVC**, avec JwtDecoder
doublé pour isoler la politique de routes. Ce ne sont pas 22 validations cryptographiques
réelles : `routeRulesAllowOnlyTheDeclaredRoles`, `absentAccessIs401BeforeDecoderOrController`,
`jwtFilterPrecedesAuthorizationAndUnusedLoginFiltersAreAbsent`. Le contrôleur Probe répond
200 quand autorisé ; les statuts métier 201/204 sont vérifiés séparément par HTTP réel.

`auth/ExternalSecretsConfigurationTest` (1 cas), `profile/ProfileResponsePrivacyTest`
(2 cas) et `auth/PrivacyLoggingIT` (2 cas HTTP) complètent la confidentialité dans #19.

## Rejouer et interpréter les résultats

```powershell
mvn clean verify
mvn '-Dtest=AuthAccountServiceTest,LoginServiceTest,AccessTokenServiceTest,JwtConfigTest,JwtSessionValidatorTest,RefreshTokenServiceTest,SecurityCurrentActorTest' test
mvn '-Dit.test=SecurityDemoIT,CampaignCreationOwnershipIT' verify
```

Surefire exécute la phase `test`, qui contient aussi des tests MVC et ModularityTest :
son total ne doit pas être annoncé comme un total de tests unitaires purs. Failsafe
exécute les classes `*IT`. Chaque clean verify produit les XML, le rapport JaCoCo et les
captures de chaîne sous `target/`. Les tests HTTP visent un vrai serveur sur port aléatoire
et PostgreSQL Testcontainers, pas le service personnel sur localhost:8081.

Le résultat final de develop est communiqué après le dernier merge pour éviter de
versionner un résultat anticipé. Aucune exécution de CI ou de Postman manuel n'est déduite
de ces résultats Maven.
