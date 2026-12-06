# Validation technique et démonstration du Brief 5

État établi le 6 décembre 2026, sur `saraabbih1/AffiliatLink`. Le [brief officiel](brief5-official.md)
est maintenant disponible. La [matrice de conformité](brief5-compliance.md) compare toutes
ses exigences au code, aux tests et aux livrables, sans importer un autre modèle de sessions.

## Livraison par PR

Les branches partent successivement de `origin/develop`, après vérification du merge précédent.

| Travail | PR vers develop | Validation avant intégration |
|---|---|---|
| SEC-5 inscription, déjà intégrée avant cet audit | [#9](https://github.com/saraabbih1/AffiliatLink/pull/9) | Réexécutée dans les régressions actuelles |
| SEC-6 login, déjà intégré | [#10](https://github.com/saraabbih1/AffiliatLink/pull/10) | Réexécuté par HTTP réel |
| SEC-7 rotation, déjà intégrée | [#11](https://github.com/saraabbih1/AffiliatLink/pull/11) | Rotation et concurrence réexécutées |
| SEC-9 logout et prérequis de tests isolés | [#12](https://github.com/saraabbih1/AffiliatLink/pull/12) | 73 phase test + 22 intégration |
| SEC-10 JWT, sessions courantes, rôles | [#13](https://github.com/saraabbih1/AffiliatLink/pull/13) | 73 phase test + 28 intégration |
| SEC-12 propriété confirmée des offres | [#14](https://github.com/saraabbih1/AffiliatLink/pull/14) | 73 phase test + 31 intégration |
| SEC-11 régressions d'authentification | [#15](https://github.com/saraabbih1/AffiliatLink/pull/15) | 73 phase test + 36 intégration |
| Documentation du modèle local avant réception du brief | [#16](https://github.com/saraabbih1/AffiliatLink/pull/16) | Vérification complète après intégration ; remplacée/complétée par le présent audit officiel |
| SEC-12 création de campagne pour son offre | [#17](https://github.com/saraabbih1/AffiliatLink/pull/17) | 75 phase test + 39 intégration ; deux advertisers, absence d'insertion après403 |
| SEC-11 couverture unitaire auth/crypto/autorisation | [#18](https://github.com/saraabbih1/AffiliatLink/pull/18) | 155 phase test + 39 intégration ; ajout de 58 cas unitaires et 22 cas de tranche MVC |
| SEC-11 secrets externes et confidentialité des logs | [#19](https://github.com/saraabbih1/AffiliatLink/pull/19) | 158 phase test + 41 intégration ; test DEBUG et doublon SQL |

Les vérifications ci-dessus se terminent par BUILD SUCCESS, sans échec, erreur ou test
ignoré. La compilation, les migrations sur PostgreSQL propre et la vérification Modulith
sont incluses. Les totaux de phase test incluent aussi des tranches MVC et ModularityTest,
pas seulement des unités pures. La commande complète est également exécutée sur develop après le dernier merge ;
ce résultat final est fourni dans le compte rendu de livraison.

GitHub ne présentait ni contrôle requis ni approbation obligatoire sur develop pendant
ces intégrations. Les résultats locaux ne sont pas présentés comme une exécution CI.
Le répertoire initial modifié et le stash ont été conservés ; les changements ont été
préparés dans un worktree distinct. Aucun changement de main ni du Google Sheet n'est requis.

## Scénarios réellement exécutés

Les classes HTTP citées utilisent le serveur Spring Boot sur port aléatoire, de vrais
JWT, le vrai décodeur et un PostgreSQL Testcontainers. Les tests MVC historiques qui
isolent les contrôleurs ne remplacent pas ces tests de sécurité.

| Scénario | Résultat vérifié | Preuve reproductible |
|---|---|---|
| Inscription advertiser/publisher | 201, PENDING, rôle de la route, hash vérifiable, aucun secret dans la réponse | AuthenticationRegressionIT |
| Email déjà utilisé / données invalides | 409 / 400 | AuthenticationRegressionIT |
| Échec de création du compte après insertion du profil | 409, profil annulé en base | AuthenticationRegressionIT |
| Login PENDING, mauvais mot de passe ou compte disabled | 401 générique, sans token | AuthenticationRegressionIT |
| Login après activation et ADMIN sans profil | 200, paire de tokens | AuthenticationRegressionIT et autres fixtures HTTP |
| GET offres avec access Publisher / sans token | 200 / 401 | SecurityIT |
| GET publishers avec Publisher / ADMIN | 403 / 200 | SecurityIT |
| JWT mal signé, algorithme interdit, claims incorrects ou absents, expiré | 401 | SecurityIT |
| Refresh présenté en Bearer | 401 | SecurityIT |
| Profil suspendu ou compte disabled avec access valide | 401 | SecurityIT |
| PATCH statut sans token / rôle commercial / ADMIN | 401 / 403 / 204 ; aucun changement après refus | SecurityIT |
| PUT offre par son propriétaire / autre advertiser | 200 / 403 ; ligne, liens de tags et catalogue inchangés après refus | OfferOwnershipIT |
| POST offre avec un advertiserId client différent | 201, propriétaire égal au profileId authentifié en réponse et en base | OfferOwnershipIT |
| POST/PUT offre sans token / Publisher / ADMIN | 401 / 403 / 403, sans écriture | OfferOwnershipIT |
| POST campagne sur sa propre offre / celle d'un autre advertiser | 201 / 403, aucun insert étranger et offre inchangée | CampaignCreationOwnershipIT |
| POST campagne sans token / Publisher / ADMIN | 401 / 403 / 403, aucun insert | CampaignCreationOwnershipIT |
| PATCH statut de campagne même par propriétaire | 403, DRAFT inchangé ; permission en attente | CampaignCreationOwnershipIT |
| Refresh valide et utilisation immédiate du nouvel access | 200 puis GET offres 200 | AuthenticationRegressionIT |
| Réutilisation de l'ancien refresh et de l'ancien access | 401 ; remplacement toujours utilisable selon la politique locale | AuthenticationRegressionIT |
| Deux renouvellements synchronisés | Un 200 et un 401, une seule ligne de remplacement utilisable | AuthenticationRegressionIT |
| Session expirée en base malgré un JWT encore frais | Refresh 401, access 401 | AuthenticationRegressionIT |
| Logout, répétition, tokens révoqués, autre connexion du même compte | 204, 204, 401, autre connexion utilisable | LogoutIT |
| Parcours continu login → JWT → absence → rôle interdit → refresh → logout | 200 → 200 → 401 → 403 → 200 → 204 ; tokens révoqués401 | SecurityDemoIT |
| Inscription en DEBUG et doublon SQL | 201 / 409, aucun email/mot de passe/nom commercial dans la capture | PrivacyLoggingIT |

## Reproduire la démo

Prérequis : Java 17, Maven ou le wrapper du dépôt et Docker démarré. Aucune clé de
signature ni aucun compte réel ne doivent être préparés pour ces tests : les fixtures
génèrent leurs propres données et les activent uniquement dans la base isolée.

```powershell
# Régression complète, compilation et vérification Modulith :
mvn clean verify

# Parcours HTTP de démonstration, sans ignorer les tests unitaires :
mvn '-Dit.test=SecurityDemoIT,CampaignCreationOwnershipIT' verify

# Une classe seulement, après compilation des tests :
mvn '-Dit.test=OfferOwnershipIT' test-compile failsafe:integration-test failsafe:verify
```

Déroulé à commenter : inscription PENDING et refus du login, activation du profil de
test puis login, contraste 200/401/403, expiration, deux advertisers et contrôle de
propriété, rotation et rejeu, concurrence, logout et autre connexion préservée.
Les valeurs des mots de passe et des tokens restent en mémoire ; les sorties exposent
les résultats des assertions et les statuts, sans afficher ces valeurs.

Les comptes rendus XML/TXT sont générés dans `target/surefire-reports` et
`target/failsafe-reports`. Les assertions SQL de propriété comparent la ligne entière de
l'offre et les liens de tags, et vérifient que le tag de la requête refusée n'a pas été créé.
Le test de concurrence synchronise le départ de deux vrais appels HTTP.

## Diagnostic corrigé et limites connues

Avant SEC-12, PUT du propriétaire retournait 403 parce que la route n'était pas autorisée.
La lecture du service montrait également l'absence de contrôle du propriétaire avant
modification. Le test de régression a reproduit ce 403 ainsi que celui du POST avant
l'implémentation. La correction ajoute la règle ADVERTISER et le contrôle métier avant
tout mapping ou enregistrement ; les tests distinguent accountId de profileId.

Avant #17, POST campagne du propriétaire retournait403 au filtre ; la lecture du service
montrait aussi l'absence de contrôle de propriété. Le test propriétaire a reproduit ce403
avant la correction. SecurityConfig autorise maintenant le rôle ADVERTISER sur cette route,
puis CampaignService contrôle le propriétaire de l'offre verrouillée avant toute mutation.
Le refus de l'autre advertiser intervient donc au contrôle métier et aucune campagne
n'est enregistrée. Les permissions de statut des campagnes ne sont pas étendues.

Le socle JWT local, y compris les claims issuer/audience/usage déjà corrigés localement,
a été repris dans SEC-10 et testé. Le code émetteur et le décodeur exigent maintenant les
mêmes claims. Les messages d'exception JWT ne sont pas imprimés ; les DTO sensibles
masquent leur représentation diagnostique.

Le texte officiel est disponible. Les points restant ouverts sont :

- Démonstration du renouvellement automatique dans une interface, si le formateur l'exige.
  Le périmètre API seul est confirmé par l'utilisateur : renouvellement via API testé,
  [automatisation côté client documentée](client-refresh.md), aucune interface revendiquée.
- Les droits de modification/statut des campagnes, laissés à confirmer par l'utilisateur.
- Une éventuelle évolution du champ advertiserId (actuellement obligatoire/positif mais
  ignoré pour attribuer le propriétaire) ; le brief officiel n'impose pas un autre DTO.
- Validation humaine du diagramme, explication sans support, soutenance et acceptation finale.
- Critères Jira : propositions documentées seulement, aucun ticket changé sur demande.
- Secret de développement ancien dans l'historique Git : le code courant exige des variables
  externes depuis #19 ; l'historique n'a pas été réécrit.

Les diagrammes et la matrice réellement appliquée sont dans [security.md](security.md).
Les durées et le refresh opaque sont des choix documentés, pas des obligations d'un
autre projet. La [démo chronométrée](demo.md) prépare les quatre temps d'évaluation.
