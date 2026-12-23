# US3 — observabilité locale

Spring Boot 4.1.2, starter OpenTelemetry, Micrometer Observation et appender
Logback OpenTelemetry 2.28.0-alpha, aligné sur le SDK 1.62.0 géré par Boot.
L'appender est explicitement installé avec
l'instance SDK gérée par Spring. Les trois signaux utilisent OTLP HTTP.

Un span métier `affiliate.postback.process` est enfant de la trace HTTP. Son
résultat vaut accepte/doublon/refuse ; la raison vient d'une liste contrôlée.
L'exception enregistrée dans le span est expurgée, sans message privé. Les logs
métier restent JSON et bénéficient du traceId/spanId de la portée courante.
Un TaskDecorator propage le contexte aux listeners asynchrones.

Les refus d'autorisation qui n'atteignent pas la règle métier utilisent AUCUNE,
et non AUTRE_MARQUE ; cette dernière raison désigne un propriétaire incompatible.

Les profils test désactivent les exports. La configuration commune et prod exigent
une activation explicite ; dev active les trois signaux vers la stack locale.
Les unités des Timer OTLP sont explicitement des secondes, conformément aux
requêtes du dashboard. Aucun identifiant métier n'est ajouté aux tags.

Compose monte un provider et un dashboard en lecture seule, sans remplacer les
sources LGTM existantes. Sept panneaux couvrent les six métriques et la durée.
Les compteurs sont cumulés depuis le démarrage, la durée est leur moyenne cumulée.

Le profil Maven cli-build isole uniquement les artefacts dans target/cli, car
l'IDE modifiait target/classes pendant les builds. La sortie de test conserve
le suffixe standard target/test-classes dans cet espace isolé, afin que les tests
Modulith reconnaissent les sources de test et vérifient toutes les classes de production.

Validation complète : `mvn -o -ntp -Pcli-build verify`, BUILD SUCCESS.
282 tests unitaires et 80 tests d'intégration réussis ; aucun échec, erreur ou
test ignoré. JaCoCo : 90,42 % lignes, 75,64 % branches, 90,71 % instructions.
Les compteurs exacts sont versionnés dans `us3-results.json`.
La démonstration réelle `c53a72e5e529` passe : 65 requêtes, 76 assertions,
zéro échec ; 54 enregistrements JSON et 13 logs postback sur 13 corrélés.
La recherche des secrets, emails, commandes et clickId des fixtures dans les
logs ne trouve aucune correspondance. Preuve : `postman-results.json`.

Le validateur Grafana passe : les sept requêtes du dashboard retournent des
données ; les six métriques métier ont des échantillons postérieurs au début
de cette démonstration. Les trois traceId exacts (accepté, doublon, refusé)
retrouvés dans les logs locaux sont présents dans Tempo, avec respectivement
2, 1 et 1 logs corrélés dans Loki. Les liens Tempo/Loki sont configurés dans
les deux sens. Preuve : `telemetry-results.json`.

Le validateur évalue les métriques à la fin du scénario, car l'application
jetable est ensuite arrêtée. Il ne confond pas une ancienne exécution avec la
nouvelle : timestamps des métriques et traceId sont vérifiés. Le provider de
dashboard utilise un polling de 30s, adapté aux montages Docker Windows.

JAR validé : SHA-256 `f5744a6b1ba7a6d34317ef03007c087c9ca61b6f93cfefbe8efa50d1b165b3dc`.
Les services temporaires sont arrêtés ; PostgreSQL utilisateur, ses volumes,
les conteneurs SonarQube et les deux stashes sont conservés. Aucun déploiement AWS.
