# Revue Jira et corrections proposées — aucune écriture

Le 6 décembre 2026, les 26 tickets du projet
[SEC](https://edu-team-m91pe19p.atlassian.net/issues/?jql=project%20%3D%20SEC)
ont été relus. L'utilisateur demande explicitement de se limiter à une revue et à des
propositions dans le dépôt. Aucun ticket, commentaire, critère ou statut n'est modifié.

## Périmètre et divergences

Les tickets citent notamment `Bouchraelqartit/AffiliateLink`, une PR #1, `UserAccount`,
`AuthSession` UUID et `RefreshToken` JWT, BCrypt, access 5 minutes, inactivité 30 minutes
et limite absolue 7 jours. Ces preuves ne démontrent pas le travail de
`saraabbih1/AffiliatLink`. Le dépôt cible contient `AuthAccount` / `RefreshSession` Long,
PBKDF2, access 15 minutes et refresh opaque avec 7 jours renouvelés à chaque rotation.
Les 69 tests mentionnés dans SEC-6/SEC-19 ne sont donc pas notre inventaire de tests.

SEC-8 est bien une tâche de **conception du diagramme, de la matrice et des frontières
Modulith**, affichée « Terminé ». Ce n'est pas un ticket manquant de logout ou de refresh.
Sa description précise elle-même que l'acceptation finale du diagramme actualisé n'est
pas revendiquée. Pour le dépôt cible, le diagramme local est maintenant dans
[security.md](security.md) ; sa revue humaine reste distincte de ModularityTest.

## État lu et propositions pour le dépôt cible

Les statuts ci-dessous sont ceux lus dans Jira, pas des statuts appliqués par cet audit.
Un statut global du projet SEC ne doit pas être remplacé sur la seule base de ce dépôt.

| Ticket | Statut lu | Correction / preuve proposée pour saraabbih1/AffiliatLink |
|---|---|---|
| SEC-1 | En cours | Séparer preuves de conception et preuves inscription/login ; PR #9/#10, unités #18. |
| SEC-2 | En cours | Remplacer le modèle et les durées étrangers par le cycle réellement décrit ; permissions de campagnes encore ouvertes. |
| SEC-3 | À faire | Lier la matrice de conformité, le plan de démo et le résultat final ; conserver une revue humaine. |
| SEC-4 | À faire | README sourcé, schémas exacts et démo préparés ; ne pas conserver le diagramme UUID 5/30/7 comme preuve locale. |
| SEC-5 | Terminé | Lier PR #9 et tests d'inscription locaux ; remplacer l'affirmation BCrypt par PBKDF2. |
| SEC-6 | Terminé | Lier PR #10 et LoginServiceTest ; paire access JWT / refresh opaque, pas deux JWT. |
| SEC-7 | Terminé | Lier PR #11/#15/#18 ; rotation atomique, ancien refresh/access refusés, remplacement préservé en cas de rejeu ; automatisation client non prouvée. |
| SEC-8 | Terminé | Remplacer le support étranger par le diagramme local lors d'une mise à jour autorisée ; acceptation humaine à recueillir. |
| SEC-9 | À faire | Fonction logout disponible dans #12 ; LogoutIT et RefreshTokenServiceTest le prouvent. |
| SEC-10 | Terminé | Matrice locale dans SecurityConfig, PR #13/#18 ; distinguer permissions de statut de profil et de campagne. |
| SEC-11 | À faire | Résultats Maven locaux et noms exacts, #15/#18/#19 ; ne pas recycler les 69 tests étrangers. |
| SEC-12 | À faire | Propriété offres #14 et création campagnes #17 vérifiées ; ne pas déclarer modification/statut des campagnes acceptés. |
| SEC-13 | À faire | OfferOwnershipIT et CampaignCreationOwnershipIT ; autres écritures campagnes en attente de décision. |
| SEC-14 | Terminé | AuthAccountService / ProfileService ; #9, sans nouvelle implémentation BCrypt. |
| SEC-15 | Terminé | AuthAccountServiceTest, ProfileServiceTest et AuthenticationRegressionIT ; #18 complète les unités. |
| SEC-16 | À faire | LogoutIT : access/refresh 401, répétition204, autres connexions utilisables. |
| SEC-17 | En cours | Endpoint et rotation déjà dans develop #11 ; modèle et politique de rejeu locaux à citer. |
| SEC-18 | Terminé | #13, capture réelle des onze filtres par SecurityDemoIT ; ne pas reprendre le filtre d'un autre modèle. |
| SEC-19 | Terminé | Inventaire exact LoginServiceTest / AccessTokenServiceTest / JwtConfigTest / JwtSessionValidatorTest dans #18. |
| SEC-20 | À faire | SecurityIT : vrais JWT ; SecurityFilterChainTest : tranche MVC, décodeur doublé ; ne pas confondre leurs portées. |
| SEC-21 | À faire | RefreshTokenServiceTest et AuthenticationRegressionIT ; retirer l'exigence de signature du refresh opaque, d'inactivité et de limite absolue non prescrites ici. |
| SEC-22 | À faire | CurrentActor dans common, comparaison profileId/advertiserId avant mutation ; création campagnes remonte à l'offre. |
| SEC-23 | Terminé | LoginService local, PBKDF2, RefreshSession Long, AUTH_JWT_SECRET ; aucune reprise de DaoAuthenticationProvider étranger. |
| SEC-24 | À faire | RefreshTokenService.logout et POST /api/auth/logout ; preuve opaque connue/idempotente, inconnue401. |
| SEC-25 | Terminé | Sources directes dans README et revue datée ajoutée aux descriptions #9–#16 ; #17/#18/#19 déjà sourcées. |
| SEC-26 | Terminé | Décrire auth_accounts et auth_refresh_sessions, identifiants Long ; ne pas créer les entités UUID citées par le ticket. |

## Critères locaux proposés pour une future mise à jour autorisée

1. **Inscription** : POST publisher/advertiser valide →201, rôle de la route, profil
   PENDING, compte/profil atomiques, hash vérifiable, ni password/hash/token en réponse ;
   invalide400, email doublon409, échec d'insertion du compte annule le profil.
2. **Connexion** : bon mot de passe et compte/profil actifs →200 ; ADMIN enabled peut
   n'avoir aucun profil. Mauvais identifiants, disabled, PENDING/SUSPENDED →401 générique.
   Access JWT HS256 900 s signé avec clé externe, refresh opaque, Cache-Control no-store.
3. **Renouvellement** : preuve valide et identité encore active →200, nouvelle paire ;
   empreinte uniquement en base, ancienne ligne révoquée, ancien access/refresh401 ;
   expiré/révoqué/inconnu401 ; deux appels concurrents donnent un200/un401. Le rejeu
   n'invalide pas le remplacement selon la politique locale. Un client automatique
   reste à intégrer/confirmer ; aucune limite d'inactivité étrangère à ajouter.
4. **Déconnexion** : preuve connue →204, répétition204 ; access/refresh concernés401,
   autres connexions conservées ; preuve inconnue/malformée401, vide400.
5. **Rôles** : sans token401 ; Publisher lit offres200 mais liste publishers403 ; ADMIN
   lit profils200 et change leur statut204 ; rôle commercial403 sur cette mutation,
   sans modification. Routes non déclarées refusées. Matrice détaillée dans security.md.
6. **Propriété offres** : création201 impose le profileId authentifié même si advertiserId
   diffère ; PUT du propriétaire200, autre advertiser403, ligne et tags inchangés.
7. **Création campagnes** : deux advertisers A/B actifs et une offre de A ; POST de A201,
   POST de B403 sans insertion ni altération de l'offre. Sans access401 ; Publisher et
   ADMIN403. Le service vérifie le propriétaire avant mapper/enregistrement.
8. **Périmètre à décider** : ne pas attribuer les droits de modification/statut des
   campagnes à partir de SEC-12/SEC-13. Les garder refusés par défaut et recueillir une
   règle explicite avant une éventuelle story séparée.

Les liens de PR du dépôt cible et leurs résultats sont regroupés dans
[brief5-validation.md](brief5-validation.md). L'absence de modification Jira conserve
l'historique de l'autre contexte et respecte la décision de l'utilisateur.
