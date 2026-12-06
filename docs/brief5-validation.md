# Validation technique et démonstration du Brief 5

État établi le 6 décembre 2026, sur `saraabbih1/AffiliatLink`. Le besoin de propriété des
offres a été confirmé explicitement par l'utilisateur. Le brief officiel n'a pas encore
été retrouvé ; aucune équivalence avec le modèle de sessions d'un autre dépôt n'est supposée.

## Livraison par PR

Les branches partent successivement de `origin/develop`, après vérification du merge précédent.

| Travail | PR vers develop | Validation avant intégration |
|---|---|---|
| SEC-5 inscription, déjà intégrée avant cet audit | [#9](https://github.com/saraabbih1/AffiliatLink/pull/9) | Réexécutée dans les régressions actuelles |
| SEC-6 login, déjà intégré | [#10](https://github.com/saraabbih1/AffiliatLink/pull/10) | Réexécuté par HTTP réel |
| SEC-7 rotation, déjà intégrée | [#11](https://github.com/saraabbih1/AffiliatLink/pull/11) | Rotation et concurrence réexécutées |
| SEC-9 logout et prérequis de tests isolés | [#12](https://github.com/saraabbih1/AffiliatLink/pull/12) | 73 unitaires + 22 intégration |
| SEC-10 JWT, sessions courantes, rôles | [#13](https://github.com/saraabbih1/AffiliatLink/pull/13) | 73 unitaires + 28 intégration |
| SEC-12 propriété confirmée des offres | [#14](https://github.com/saraabbih1/AffiliatLink/pull/14) | 73 unitaires + 31 intégration |
| SEC-11 régressions d'authentification | [#15](https://github.com/saraabbih1/AffiliatLink/pull/15) | 73 unitaires + 36 intégration |

Les vérifications ci-dessus se terminent par BUILD SUCCESS, sans échec, erreur ou test
ignoré. La compilation, les migrations sur PostgreSQL propre et la vérification Modulith
sont incluses. Le dernier code Java vérifié avant la PR documentaire est `1a3edf7`.
La commande complète doit également être exécutée sur le develop après le dernier merge ;
ce résultat final est fourni dans le compte rendu de livraison.

GitHub ne présentait ni contrôle requis ni approbation obligatoire sur develop pendant
ces intégrations. Les résultats locaux ne sont pas présentés comme une exécution CI.
Le répertoire initial modifié et le stash ont été conservés ; les changements ont été
préparés dans un worktree distinct. Aucun changement de main ni du Google Sheet n'est requis.

## Scénarios réellement exécutés

Les quatre classes HTTP utilisent le serveur Spring Boot sur port aléatoire, de vrais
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
| Refresh valide et utilisation immédiate du nouvel access | 200 puis GET offres 200 | AuthenticationRegressionIT |
| Réutilisation de l'ancien refresh et de l'ancien access | 401 ; remplacement toujours utilisable selon la politique locale | AuthenticationRegressionIT |
| Deux renouvellements synchronisés | Un 200 et un 401, une seule ligne de remplacement utilisable | AuthenticationRegressionIT |
| Session expirée en base malgré un JWT encore frais | Refresh 401, access 401 | AuthenticationRegressionIT |
| Logout, répétition, tokens révoqués, autre connexion du même compte | 204, 204, 401, autre connexion utilisable | LogoutIT |

## Reproduire la démo

Prérequis : Java 17, Maven ou le wrapper du dépôt et Docker démarré. Aucune clé de
signature ni aucun compte réel ne doivent être préparés pour ces tests : les fixtures
génèrent leurs propres données et les activent uniquement dans la base isolée.

```powershell
# Régression complète, compilation et vérification Modulith :
mvn clean verify

# Parcours HTTP de démonstration, sans ignorer les tests unitaires :
mvn '-Dit.test=AuthenticationRegressionIT,SecurityIT,LogoutIT,OfferOwnershipIT' verify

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

Le socle JWT local, y compris les claims issuer/audience/usage déjà corrigés localement,
a été repris dans SEC-10 et testé. Le code émetteur et le décodeur exigent maintenant les
mêmes claims. Les messages d'exception JWT ne sont pas imprimés ; les DTO sensibles
masquent leur représentation diagnostique.

À confirmer avec le brief officiel, sans modifier le modèle sur la base de tickets étrangers :

- La matrice complète, notamment les lectures de profils propres et la gestion des campagnes.
- Le contrat définitif du champ advertiserId à la création : la version actuelle le conserve
  obligatoire et positif, tout en imposant le propriétaire authentifié.
- L'adéquation des durées locales et de la politique de rotation/révocation au brief ; le code
  actuel utilise 15 minutes pour l'access, 7 jours par refresh, sans limite absolue distincte.
- La validation humaine du diagramme, du scénario de soutenance et de l'ensemble des critères
  d'acceptation du Brief 5. La conformité globale n'est pas déclarée sans ce document.

Les diagrammes et la matrice réellement appliquée sont dans [security.md](security.md).
