# Présentation et démonstration — Brief 5

Support préparé le 6 décembre 2026. Les scénarios serveur ci-dessous ont été exécutés
par HTTP réel avec PostgreSQL isolé ; la soutenance orale n'a pas été effectuée par les tests.

## Préparation

Java 17, Maven (ou mvnw.cmd), Docker Desktop disponible. Aucune clé ni compte personnel
à fournir : les tests génèrent des secrets et des emails de test en mémoire. Aucun
token, mot de passe, hash ou corps de réponse d'authentification ne doit être affiché.

```powershell
# Depuis le dépôt : les tests unitaires restent exécutés.
mvn '-Dit.test=SecurityDemoIT,CampaignCreationOwnershipIT' verify

# Complément : propriété des offres, expiration/rejeu/concurrence, validation JWT.
mvn '-Dit.test=OfferOwnershipIT,AuthenticationRegressionIT,SecurityIT,LogoutIT' verify

# Vérification complète :
mvn clean verify
```

Les ports sont aléatoires ; ces commandes ne visent pas le serveur personnel 8081.
L'activation des profils est une fixture dans la base Testcontainers uniquement. Pour
un lancement manuel, suivre le README ; utiliser des comptes de démo déjà actifs et un
ADMIN préparé par un canal interne autorisé, sans ouvrir une route publique de création
  d'ADMIN ou modifier directement la base personnelle pour la démonstration.

## Présentation — 5 minutes

| Temps | Sujet à expliquer |
|---|---|
| 0:00–1:00 | Incident du client : changer offerId/advertiserId permet une usurpation ; attendu = identité fiable, rôle, propriétaire. |
| 1:00–2:00 | Diagramme AuthAccount/RefreshSession/Profile/Offer/Campaign ; différences accountId, profileId et sid ; limites Modulith. |
| 2:00–3:00 | PBKDF2, HS256 et clé externe, access15min, refresh opaque empreinté ; choix et références README. |
| 3:00–4:00 | Filtre JWT → décodeur → session/compte/profil → rôle → contrôleur → contrôle propriétaire. |
| 4:00–5:00 | Tests, PR successives et limites annoncées : automatisation client, droits de campagnes en attente, revue finale humaine. |

## Démonstration fonctionnelle — 10 minutes

Les lignes `DEMO | ... | HTTP ...` proviennent de la réponse réelle et sont vérifiées
par assertion dans `SecurityDemoIT.loginJwtRefusalsRefreshAndLogoutInOneSession`.

| Temps | Action | Statut réellement observé |
|---|---|---|
| 0:00–1:00 | Présenter le compte de test et la distinction inscription PENDING / compte actif. La fixture inscrit un Publisher. | 201 à l'inscription ; cas PENDING401 dans AuthenticationRegressionIT |
| 1:00–2:00 | POST /api/auth/login du Publisher actif ; conserver la paire en mémoire. | 200 |
| 2:00–3:00 | GET /api/offres, Authorization Bearer access reçu directement. | 200 |
| 3:00–4:00 | Même GET sans Authorization. Expliquer le trajet Anonymous → refus → entry point. | 401, ProblemDetail |
| 4:00–5:00 | GET /api/publishers avec le Publisher. Expliquer identité valide, rôle insuffisant. | 403, ProblemDetail |
| 5:00–6:00 | POST /api/auth/refresh, preuve en JSON, sans bearer ; GET offres avec le nouvel access. | 200 puis 200 |
| 6:00–7:00 | Rejouer l'ancien refresh. Expliquer rotation et refus, sans prétendre que cela révoque le remplacement. | 401 |
| 7:00–8:00 | POST /api/auth/logout avec la preuve de remplacement. GET et refresh après logout. | 204, puis 401 et 401 |
| 8:00–9:00 | CampaignCreationOwnershipIT : A crée une campagne sur son offre ; B change offerId et tente. Assertions SQL de non-insertion. | 201 pour A, 403 pour B, aucune campagne étrangère |
| 9:00–10:00 | Montrer les noms de tests, les résultats Maven et les PR ; signaler les critères à confirmer. | Aucun secret à l'écran |

La durée dépend de la machine : lancer Maven avant le début du créneau et garder les
rapports ouverts. Ne pas passer les dix minutes à attendre un téléchargement d'image.
La démonstration valide le renouvellement serveur par appel explicite ; elle ne démontre
pas une interface client qui le déclenche automatiquement. Ne pas présenter cette
automatisation comme exécutée dans une interface. Le périmètre API seul est confirmé :
renouvellement via API testé, [renouvellement automatique côté client documenté](client-refresh.md).
Une interface démontrant ce comportement reste à confirmer avec le formateur si exigée.

Pour Postman manuel : No Auth sur login/refresh/logout, access uniquement sur les routes
métier, variables sensibles non exportées, console fermée. Aucun résultat Postman manuel
nouveau n'est revendiqué par ces tests Maven.

## Entretien technique — 10 minutes

Expliquer sans support :

- Pourquoi un JWT frais et bien signé peut être refusé : issuer/audience/usage/exp,
  session révoquée ou expirée, compte/profil inactif, claims devenus incohérents.
- Où sont les onze filtres : capture réelle `target/security-runtime-filter-chain.txt`.
  Distinguer échec du bearer traité dans son filtre, absence de bearer traitée après
  autorisation et 403 métier traduit par GlobalExceptionHandler.
- Pourquoi le propriétaire vient du profileId fiable, jamais du sujet accountId ni du
  champ advertiserId du client ; où s'effectue la comparaison avant tout enregistrement.
- Pourquoi stocker une empreinte du refresh, verrouiller sa ligne et sérialiser les
  renouvellements côté client ; effet du logout et d'un rejeu selon la politique locale.
- Pourquoi STATELESS n'élimine pas les consultations métier en base ni nécessairement
  la présence de SessionManagementFilter ; sécurité de rôle et données restent distinctes.

## Code review et mise en situation — 10 minutes

0–3 min : SecurityConfig, JwtConfig et JwtSessionValidator, tests de refus avant lookup.
3–6 min : OfferService/CampaignService et tests à deux advertisers, assertions de base
inchangée après 403. 6–8 min : RefreshTokenService, verrou/transaction et concurrence.
8–10 min : sources, diagramme, limites du client automatique et permissions de campagnes.

Afficher les rapports d'assertions et les statuts, jamais un `.env`, une variable de clé
ou une réponse contenant les tokens. La validation finale reste « En cours » jusqu'à la
revue humaine, même si la compilation et tous les tests passent.
