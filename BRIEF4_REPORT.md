# Rapport de validation du Brief 4

## Audit initial — 2 décembre 2026

Branche déjà présente : `feature/brief-4-finalization`, commit initial `af7d926`.
`git status --short` : seul `.concord/` est non suivi ; aucun changement de code local.
Java 17, Maven et Docker Desktop sont disponibles. Aucun changement de dépendance majeure prévu.

Commande exécutée avant modification : `mvn clean verify`.
Résultat : **73 tests, 3 failures, 10 errors, 0 skipped, BUILD FAILURE**.
Le journal initial est conservé dans `logs/brief4-initial.log` (ignoré par Git).

Causes : ProfileMapper absent des mocks, anciens appels save/findAll,
validation ProfileApi et résolution des tags refactorisées, ancien OfferApi dans
CampaignServiceTest au lieu d'OfferRepository, campagnes mockées sans vraie transition.
Le test de démarrage utilisait PostgreSQL local ; il faut l'isoler avec Testcontainers.

## Checklist avant corrections

| Exigence | État initial | Travail nécessaire |
|---|---|---|
| Entités Profile, mappings, architecture | Tests existants | Conserver et compléter |
| Services Profile, Offer, Campaign | Incorrect | Adapter mocks, assertions et interactions |
| Transitions Campaign exhaustives | Manquant | Matrice paramétrée des 16 transitions |
| Montants et dates | Incomplet | Limites, invalides et validation métier |
| Repository PostgreSQL | Partiel | DataJpaTest, JPQL, tags, tri et contraintes |
| Contrôleurs | Partiel | Offer/Campaign et contrats ProblemDetail |
| Modulith | Publication Profile seulement | Réception Offer et effet persistant |
| Intégration complète | Profile seulement | Cinq scénarios, aucun mock applicatif |
| Surefire/Failsafe et nommage | Incorrect | Séparer Test et IT explicitement |
| JaCoCo | Rapport sans seuil | Couverture combinée, seuil de lignes 60 % |
| SonarQube | Manquant | Service Docker isolé et analyse réelle |
| Documentation et traçabilité | Manquant | Résultats mesurés et reproduction |

La base locale et ses volumes sont conservés. Les migrations V1 à V6 restent inchangées.
Le schéma local possède déjà une V7 absente du dépôt ; les tests utiliseront des bases neuves.

## Validation finale

Commande finale réellement exécutée : `mvn clean verify`.
Terminée le **2 décembre 2026 à 15:46:44 UTC**, en **3 min 38 s**, avec **BUILD SUCCESS**.

| Groupe | Exécutés | Réussis | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|---:|
| Surefire : tests unitaires et architecture sans Spring | 136 | 136 | 0 | 0 | 0 |
| Failsafe : repositories PostgreSQL | 27 | 27 | 0 | 0 | 0 |
| Failsafe : contrôleurs WebMvcTest | 37 | 37 | 0 | 0 | 0 |
| Failsafe : modules ApplicationModuleTest | 3 | 3 | 0 | 0 | 0 |
| Failsafe : intégration complète et démarrage | 11 | 11 | 0 | 0 | 0 |
| **Total** | **214** | **214** | **0** | **0** | **0** |

Les nombres incluent chaque invocation paramétrée, pas uniquement le nombre de méthodes.
Ils proviennent des **28 rapports XML JUnit** (14 suites Surefire et 14 suites Failsafe).
Le script `scripts/Measure-Brief4.ps1` recalcule ces résultats sans nombres codés en dur.

**JaCoCo : 667 lignes couvertes / 756 lignes mesurées = 88,23 %** ; 89 lignes non couvertes.
Le contrôle `jacoco:check` confirme « All coverage checks have been met ».
Les rapports `target/site/jacoco/index.html` et `target/site/jacoco/jacoco.xml`
existent et sont non vides. Les données unitaires et d'intégration sont réunies. Le 87 % affiché en page d'accueil HTML mesure les instructions ; le seuil du brief porte sur les lignes (88,23 %).

Preuves locales : `logs/brief4-isolated-verify.log`, `logs/brief4-test-summary.json`,
`target/surefire-reports`, `target/failsafe-reports`, `target/site/jacoco`.

**SonarQube Community Build 26.11.0.134175 : analyse réussie le 2 décembre 2026 à 15:50:32 UTC.**

| Mesure serveur | Résultat |
|---|---:|
| Bugs | **0** |
| Vulnérabilités | **0** |
| Code smells | **0** |
| Security hotspots | **0** |
| Tests importés | **214** |
| Test failures / errors / skipped | **0 / 0 / 0** |
| Couverture globale Sonar | **85,2 %** |
| Couverture des lignes Sonar | **91,0 %** (523 / 575 lignes) |
| Quality Gate « Sonar way » | **PASSED / OK** |

Commande réelle : `mvn sonar:sonar -Dsonar.qualitygate.wait=true`, code retour **0**,
**BUILD SUCCESS**. Le scanner Maven est en version **5.5.0.6356**. Il utilise un JRE
21 provisionné automatiquement pour analyser les sources Java 17, sans changer la
version Java du projet. Le journal confirme l'import d'un rapport XML JaCoCo et des
214 tests des deux phases Maven.

Le profil Java intégré « Sonar way core » contient **263 règles actives** ; le profil
XML contient **20 règles actives**. Aucun profil n'a été allégé, aucune issue n'a été
marquée false positive et aucun fichier source n'a été exclu de l'analyse des bugs.
La recherche des BUG/VULNERABILITY non résolus renvoie également un total de **0**.
Les mesures Sonar portent sur les fichiers source indexés ; le contrôle Maven du
brief utilise les **756 lignes du rapport JaCoCo**, y compris les mappers générés.

Révision analysée : `3b459528ee9480b7e85e929b4d0d2af5bd4a35e2`.
Tâche serveur : `d6f99d4a-2ae4-4159-84ec-5b983e55588a`, statut **SUCCESS**.
Analyse : `126761bb-b7d2-465d-9b8c-2b672be9d190`, aucun avertissement serveur.

[Tableau de bord local](http://localhost:9001/dashboard?id=affiliatlink).
Preuves locales : `logs/brief4-sonar-analysis.log`, `logs/brief4-sonar-measures.json`,
`logs/brief4-sonar-issues.json`, `logs/brief4-sonar-final-evidence.json` et
`target/sonar/report-task.txt`.

Le mot de passe administrateur initial a été remplacé sur cette nouvelle instance.
Il est conservé chiffré avec Windows DPAPI dans `logs/brief4-sonar-admin.clixml`,
lisible uniquement par le compte Windows qui l'a créé. Les tokens temporaires
d'analyse ont été révoqués après utilisation. Aucun mot de passe administrateur ou
token n'est ajouté à Git. Pour accéder au mot de passe local depuis ce même compte :

```powershell
$credential = Import-Clixml .\logs\brief4-sonar-admin.clixml
$credential.GetNetworkCredential().Password
```

**Aucun blocage restant pour les exigences du Brief 4.** Les treize erreurs initiales
provenaient de tests devenus obsolètes ; aucune modification des règles métier n'a
été nécessaire. Le Brief 5 et le travail de sécurité présent dans l'autre répertoire
restent en dehors de cette branche.

## Corrections et décisions

- `ProfileServiceTest` : mock ProfileMapper, `saveAndFlush`, `findPublishers` et
  `findAdvertisers`, réponses DTO et validation via ProfileApi. Les deux refus
  d'email dupliqué vérifient explicitement l'absence de `save` **et** de `saveAndFlush`.
- `OfferServiceTest` : `requireActiveAdvertiser` remplace l'ancien booléen ; les
  exceptions métier sont testées directement. La résolution des tags vérifie
  l'insertion idempotente puis la lecture, et leur réutilisation entre deux offres.
- `CampaignServiceTest` : OfferRepository remplace l'ancien OfferApi, ajout de tous
  les mocks du constructeur et utilisation de vraies entités pour les transitions.
  Un `InOrder` contrôle que les campagnes précédentes sont mises en pause et
  flushées avant l'enregistrement de la nouvelle campagne ACTIVE.
- Les règles existantes sont conservées : 5 transitions Campaign autorisées sur
  16 paires possibles ; CPA_PERCENT accepte les deux bornes 0 et 100 ; une fin
  égale au jour courant n'est pas encore expirée. Les matrices testent ces choix.
- `OfferRepositoryIT` est maintenant un slice `@DataJpaTest`, avec PostgreSQL 17
  fourni par `@ServiceConnection`, comme les autres repositories. Les transactions
  de tests sont annulées automatiquement après chaque méthode.
- Les contrôleurs Profile et Advertiser et le test de démarrage ont été renommés
  en `*IT` sans retirer leurs scénarios. GlobalExceptionHandlerTest reste un test
  sans contexte Spring, construit avec MockMvc standalone.
- Les tests complets n'utilisent aucun mock applicatif. Ils passent par MockMvc,
  puis lisent les valeurs réellement persistées avec JDBC. Les UUID d'emails et les
  critères advertiserId isolent les données, sans supprimer de données partagées.
- Scenario et Awaitility attendent un état commité pendant au plus 15 secondes.
  Une suspension vérifie également qu'un autre annonceur conserve sa campagne ACTIVE.
- Surefire et Failsafe ont des motifs explicites et partagent l'agent JaCoCo avec
  `append=true`. Le rapport et le contrôle du seuil s'exécutent après Failsafe.
  Les exclusions de couverture ne concernent aucun service ni règle métier.
- SonarQube est isolé sur le port 9001 et des volumes distincts ; aucun volume
  existant, service PostgreSQL local ou ancien conteneur SonarQube n'est supprimé.
- Les technologies et versions applicatives sont conservées. Seul le plugin
  d'analyse Sonar Maven est ajouté, avec une version explicite.
- Une exécution intermédiaire a rencontré des classes manquantes : des sorties
  compilées dans `target` ont été réécrites pendant l'exécution. La validation finale
  est relancée depuis `clean`, après les modifications Java. SonarQube est arrêté
  pendant les tests pour limiter la pression mémoire ; les JVM de tests ont 768 Mio.

## Traçabilité fonctionnelle

Les chemins ci-dessous partent de `src/test/java/ma/youcode/affiliatlink/`.
Chaque ligne PASS a été recoupée avec les méthodes réellement exécutées dans les rapports XML JUnit.

| Exigence | Fichier de test | Méthode | Résultat |
|---|---|---|---|
| Publisher PENDING | profile/mapper/ProfileMapperTest.java | shouldMapPublisherAndPreservePendingDefault | PASS |
| Advertiser PENDING | profile/mapper/ProfileMapperTest.java | shouldMapAdvertiserAndPreservePendingDefault | PASS |
| Email Publisher dupliqué, aucune écriture | profile/services/ProfileServiceTest.java | shouldRejectDuplicatePublisherEmail | PASS |
| Email Advertiser dupliqué, aucune écriture | profile/services/ProfileServiceTest.java | shouldRejectDuplicateAdvertiserEmail | PASS |
| HTTP 409 et un seul profil persisté | integration/FullWorkflowIT.java | shouldRejectDoubleRegistrationAndPersistExactlyOneProfile | PASS |
| Publication de ProfileSuspended | profile/ProfileModuleIT.java | shouldPublishEventWhenAdvertiserIsSuspended | PASS |
| Activation sans événement de suspension | profile/ProfileModuleIT.java | shouldNotPublishSuspendedEventWhenAdvertiserIsActivated | PASS |
| Profil inexistant HTTP 404 | profile/AdminProfileControllerIT.java | shouldReturn404WhenProfileNotFound | PASS |
| Toutes les transitions Campaign, permises et interdites | offer/entity/CampaignTest.java | shouldEnforceEveryStatusTransition (16 cas) | PASS |
| Campagne expirée et limite du jour courant | offer/entity/CampaignTest.java | shouldCheckExpiryIncludingTodayBoundary (3 cas) | PASS |
| Refus d'activation expirée au niveau service | offer/service/CampaignServiceTest.java | shouldRejectActivationOfExpiredCampaign | PASS |
| CPC/CPL/CPA_FIXED > 0 ; CPA_PERCENT 0 et 100 inclus | offer/service/CampaignServiceTest.java | shouldCreateDraftCampaignForValidPayoutBoundaries (6 cas) | PASS |
| Montants invalides, absence d'enregistrement | offer/service/CampaignServiceTest.java | shouldRejectInvalidPayoutBoundariesWithoutSaving (8 cas) | PASS |
| Fin strictement après début | offer/service/CampaignServiceTest.java | shouldRejectEndDateNotStrictlyAfterStartDate (2 cas) | PASS |
| Contraintes SQL de montants et dates | offer/repository/CampaignRepositoryIT.java | shouldEnforcePayoutChecksInPostgres ; shouldEnforceStrictDateOrderInPostgres | PASS |
| Pause flushée avant activation suivante | offer/service/CampaignServiceTest.java | shouldFlushPreviousCampaignPauseBeforeActivatingTheNextCampaign | PASS |
| Deux activations successives réellement persistées | integration/FullWorkflowIT.java | shouldActivateTwoCampaignsSuccessivelyAndPersistOnlyTheLatestActive | PASS |
| Unicité ACTIVE garantie en PostgreSQL | offer/repository/CampaignRepositoryIT.java | shouldEnforceOneActiveCampaignPerOfferInPostgres | PASS |
| Annonceur inexistant ou inactif refusé via API réelle | integration/FullWorkflowIT.java | shouldRejectUnknownAndInactiveAdvertisersWithoutPersistingOffers | PASS |
| Tags minuscules et dédoublonnés | offer/service/OfferServiceTest.java | shouldNormalizeAndDeduplicateTags | PASS |
| Partage persistant des tags | offer/repository/OfferRepositoryIT.java | shouldFilterBySharedTagIgnoringCaseWithoutDuplicateOffers | PASS |
| Critère advertiserId isolé | offer/repository/OfferRepositoryIT.java | shouldFilterOffersByAdvertiserId | PASS |
| Critère niche isolé | offer/repository/OfferRepositoryIT.java | shouldFilterOffersByNicheIgnoringCase | PASS |
| Critère keyword isolé | offer/repository/OfferRepositoryIT.java | shouldFilterOffersByKeywordIgnoringCase | PASS |
| Critère tag isolé | offer/repository/OfferRepositoryIT.java | shouldFilterBySharedTagIgnoringCaseWithoutDuplicateOffers | PASS |
| Combinaison des quatre critères | offer/repository/OfferRepositoryIT.java | shouldCombineAllFourCriteriaIncludingTag | PASS |
| Recherche sans critère et critères blancs | offer/repository/OfferRepositoryIT.java | shouldReturnAllOffersWhenFiltersAreNull ; shouldReturnAllOffersForBlankFilters | PASS |
| Pagination et tri ascendant/descendant | offer/repository/OfferRepositoryIT.java | shouldSortAndReadSecondPage | PASS |
| JPQL Campaign, offre/statut/exclusion | offer/repository/CampaignRepositoryIT.java | shouldSelectCampaignsByOfferAndStatusAndExcludeRequestedId | PASS |
| JPQL Profile, sous-types et emails actifs | profile/ProfileRepositoryIT.java | shouldSeparateProfileSubtypesAndSelectOnlyActivePublisherEmails | PASS |
| Contrôleurs Offer, 201/400/404/409 et ProblemDetail | offer/controller/OfferControllerIT.java | shouldCreateOfferAndReturnItsContent ; shouldRejectInvalidOfferBeforeCallingService ; shouldReturn404ForUnknownAdvertiser ; shouldReturn409ForInactiveAdvertiser | PASS |
| Contrôleurs Campaign, 201/400/404/409 et ProblemDetail | offer/controller/CampaignControllerIT.java | shouldCreateCampaignAndReturnDraft ; shouldReturn400ForInvalidDateOrderReportedByService ; shouldReturn404ForUnknownOffer ; shouldReturn409ForInvalidTransition | PASS |
| Architecture ApplicationModules.verify | ModularityTest.java | verifiesModuleStructure | PASS |
| Réception Modulith et pause réelle isolée par annonceur | offer/OfferModuleIT.java | shouldReceiveProfileSuspendedAndPauseOnlyTheMatchingAdvertisersCampaign | PASS |
| Parcours 1 : inscription puis consultation | integration/FullWorkflowIT.java | shouldRegisterAdvertiserAndReadItsPendingProfile | PASS |
| Parcours 2 : double inscription | integration/FullWorkflowIT.java | shouldRejectDoubleRegistrationAndPersistExactlyOneProfile | PASS |
| Parcours 3 : offre et deux campagnes | integration/FullWorkflowIT.java | shouldActivateTwoCampaignsSuccessivelyAndPersistOnlyTheLatestActive | PASS |
| Parcours 4 : recherche paginée via API | integration/FullWorkflowIT.java | shouldSearchPageAndSortOffersThroughTheApi | PASS |
| Parcours 5 : suspension et effets persistés | integration/FullWorkflowIT.java | shouldPauseSuspendedAdvertisersCampaignsAndLeaveOtherAdvertisersUntouched | PASS |
| Notifications existantes et échec SMTP | offer/listener/PublisherNotificationListenerTest.java | shouldNotifyEachActivePublisherIndividually ; shouldExposeDeliveryFailureToTheModulithRetryMechanism | PASS |

## Fichiers concernés

Configuration : `pom.xml`, `compose.yaml`, `src/test/resources/application.yaml`,
`.gitignore` (cache local `.sonar/`).
Documentation : `README.md`, `BRIEF4_REPORT.md`, `scripts/Measure-Brief4.ps1`.

Tests corrigés/conservés : ProfileServiceTest, OfferServiceTest, CampaignServiceTest,
OfferRepositoryIT, ProfileRepositoryIT, ProfileModuleIT, ProfileIntegrationIT,
CampaignMapperTest. Renommages : ProfileControllerTest → ProfileControllerIT,
AdvertiserControllerTest → AdvertiserControllerIT,
AffiliatLinkApplicationTests → AffiliatLinkApplicationIT.

Tests ajoutés : CampaignTest, OfferTest, TagTest, ProfileMapperTest,
PublisherNotificationListenerTest, CampaignRepositoryIT, OfferControllerIT,
CampaignControllerIT, OfferModuleIT, FullWorkflowIT.

Les autres tests existants, dont OfferMapperTest, ProfileTest,
ProfileSuspendedListenerTest, GlobalExceptionHandlerTest, AdminProfileControllerIT,
ModularityTest et TestcontainersSmokeIT sont conservés et exécutés.

## Reproduction

```powershell
mvn clean verify
.\scripts\Measure-Brief4.ps1
docker compose --profile quality up -d sonarqube
# Attendre UP et définir SONAR_TOKEN comme expliqué dans README.md.
$env:SONAR_HOST_URL = 'http://localhost:9001'
mvn sonar:sonar '-Dsonar.qualitygate.wait=true'
Remove-Item Env:SONAR_TOKEN
```

Les commandes équivalentes avec `.\mvnw.cmd` figurent dans le README.
Les rapports HTML/XML et JUnit sont dans `target`, les journaux locaux dans `logs`.
Ces répertoires sont ignorés par Git. Aucun push, merge ou changement Jira n'est effectué.

## Isolation du travail

Le 2 décembre 2026 à 15:40:58 UTC, une action externe a changé la branche du
répertoire partagé vers develop puis feature/SEC-6-security-login. La première
analyse Sonar a alors échoué avec des fichiers source introuvables, avant tout
résultat serveur. Les commits du Brief 4 étaient déjà conservés.

La finalisation se poursuit dans le worktree `C:/Users/pc/Desktop/AffiliatLink-brief4`
sur `feature/brief-4-finalization`. Aucune modification du Brief 5 n'y est incluse.
Le répertoire initial conserve son travail de sécurité ; seules nos additions de
documentation inchangées ont été déplacées vers le worktree dédié. Un nouveau
`mvn clean verify` et l'analyse Sonar sont exécutés depuis cette copie stable.
Le nom Compose explicite `affiliatlink` permet de réutiliser les conteneurs et
volumes qualité existants depuis les deux chemins.
