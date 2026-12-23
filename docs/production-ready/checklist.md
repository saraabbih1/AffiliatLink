# Production Ready — suivi vérifiable

Sources : PDF officiel « AffiliateLink: Production-Ready Features » et onglet
Production-Ready du suivi fourni (consultés le 22 décembre 2026).

- [x] US1 : revue configuration, profils, confidentialité, tests et README (353 tests réussis).
- [x] US1 : [PR #23](https://github.com/saraabbih1/AffiliatLink/pull/23), fusionnée dans develop.
- [x] US2 : Actuator sécurisé, metadata, métriques bornées après commit, tests (361 réussis).
- [x] US2 : [PR #24](https://github.com/saraabbih1/AffiliatLink/pull/24), fusionnée dans develop.
- [x] US3 : OTLP logs/métriques/traces, Observation postback, dashboard reproductible,
  preuve réelle dans LGTM et tests (362 réussis).
  Livraison : [PR #25](https://github.com/saraabbih1/AffiliatLink/pull/25).

Le projet utilise Spring Boot 4.1.2, conformément au PDF. Les tags officiels sont :
`facturable=true|false`, `resultat=accepte|doublon|refuse`,
`raison=CLIC_INCONNU|AUTRE_MARQUE|FENETRE_DEPASSEE|TYPE_INCOMPATIBLE|BUDGET_EPUISE|AUCUNE`,
`modele=CPC|CPL|CPA`, `decision=validee|refusee`,
`cause=budget_epuise|advertiser_suspendu`. Le compteur de limites n'a aucun tag.

Les états déclarés dans le suivi partagé ne constituent pas une preuve de validation.
Les anciens briefs, migrations, stashes, secrets, base et volumes sont préservés.
