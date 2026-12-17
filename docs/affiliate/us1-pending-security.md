# US1 — sécurité ciblée des publishers PENDING

Cette adaptation est réalisée sur `feature/US1-participation`, à la demande explicite
de l’utilisatrice. La branche reste limitée à US1 et à cette politique de sécurité ;
les autres US sont livrées séparément dans la branche d’intégration.

## Contrat autorisé

- Un publisher PENDING avec un compte enabled et un mot de passe valide peut se connecter.
- Le JWT et la session ont le format, la signature, les claims et les durées existants.
- Ce JWT ne passe la validation de statut que pour `POST /api/v1/campaigns/{id}/participations`.
- ParticipationService relit l’éligibilité et renvoie 409 sans insérer de participation.
- Toutes les autres routes protégées restent refusées avec ce JWT tant que le profil est PENDING.
- Le refresh reste refusé tant que PENDING ; la preuve n’est pas consommée par cet échec.
- Le statut courant est lu en base via LoginProfileStatus, et non obtenu d’un claim de statut.
- SUSPENDED et compte désactivé ne bénéficient jamais de cette exception, même avec un JWT déjà émis.
- Les utilisateurs ACTIVE conservent leur accès habituel et la rotation de refresh existante.

## Implémentation

`LoginService.authenticate` conserve le contrôle du mot de passe et ajoute seulement
l’éligibilité du publisher PENDING. Sa méthode `canLogIn`, utilisée par le refresh et
les accès généraux, conserve sa politique ACTIVE.

`PendingPublisherParticipationAccess` contrôle la méthode HTTP et le chemin exact,
puis demande à LoginService de vérifier le type publisher, enabled et le statut actuel
fourni par `LoginProfileStatus.isPendingPublisher`. L’implémentation reste dans profile,
par une interface publique appartenant à auth : aucune dépendance auth vers un interne
de profile n’est créée.

`JwtSessionValidator` conserve les contrôles de session, compte, rôle et profileId.
La signature, l’émetteur, l’audience, l’expiration et token_use restent validés par
JwtConfig avant ce validateur. L’exception PENDING est uniquement un élargissement
du contrôle de statut sur le POST précisé, sans mécanisme d’authentification parallèle.

## Preuves

`PendingPublisherSecurityIT` vérifie avec de vrais JWT et PostgreSQL Testcontainers :
login limité, participation 409 sans insertion, autres routes 401, rôle advertiser
403, JWT absent/invalide 401, passage à ACTIVE et 201, puis suspension avec refus du
JWT déjà émis, du login et du refresh. La requête conserve son JWT pendant les
changements de statut, ce qui prouve la prise en compte de la base actuelle.

`PendingPublisherParticipationAccessTest`, `LoginServiceTest`, `JwtSessionValidatorTest`,
`RefreshTokenServiceTest`, `AuthenticationRegressionIT`, `SecurityIT` et `LogoutIT`
couvrent les règles et les comportements précédents. Le test historique d’inscription
est conservé et actualisé pour la seule exception PENDING publisher explicitement
autorisée. Aucun test n’est désactivé. Le résultat du build de cette branche est
consigné dans le rapport final de livraison.

`mvn clean verify` exécuté sur cette branche : **220 tests réussis** (173 unitaires et
47 intégrations), zéro échec, erreur ou test ignoré. ApplicationModules.verify() passe.
Les deux tests PendingPublisherSecurityIT couvrent aussi les mauvais mots de passe,
les comptes désactivés et la preuve refresh utilisable après activation, puis refusée
après suspension. Ni develop ni main n’ont été modifiées.
