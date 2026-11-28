# Feuille de route du ticket #69 · Serveur d’autorisation dans la CI

**Branche** `exp-issue69-codex` · **Section / chapitre** Sec41_Chap378 · **Base** [c38a94a7](https://github.com/PierreSQS/spring-7-rest-mvc/commit/c38a94a70fa34aa1dd5fea7edb7b88ed8e0c9a32)

**Statut** Conception validée, rédigée avant l’implémentation.

Le ticket #69 doit prouver que le serveur Spring Boot `spring-7-auth-server-jt` émet un vrai JWT et que l’API Spring Boot `spring-7-rest-mvc` l’accepte sur une route protégée. L’expérimentation se déroule sur `exp-issue69-codex`. Le ticket #44 garde son scénario distinct de création d’une bière. Le ticket #62 pourra reprendre le démarrage du serveur pour Postman. [Ticket #69](https://github.com/PierreSQS/spring-7-rest-mvc/issues/69) · [Ticket #44](https://github.com/PierreSQS/spring-7-rest-mvc/issues/44) · [Ticket #62](https://github.com/PierreSQS/spring-7-rest-mvc/issues/62)

## 1. Rendre le secret du client OAuth configurable

`SecurityConfig` enregistre actuellement `oidc-client` avec une valeur de développement intégrée. Le serveur d’autorisation devra lire `AUTH_E2E_CLIENT_SECRET` au démarrage quand la variable est définie et conserver la valeur locale actuelle quand elle est absente. La version utilisée par la CI sera épinglée au correctif [299beaa](https://github.com/PierreSQS/spring-7-auth-server-jt/commit/299beaab8f243b97de9bdaccec3724e87ae265fa), préparé à partir de `8-package-refactor-sb411` et publié sur `exp-issue69-ci-secret`. La valeur du secret de CI sera distincte de celle de développement. [Configuration d’origine](https://github.com/PierreSQS/spring-7-auth-server-jt/blob/54bba806176666a46e1ebadd921f85b9223f460c/src/main/java/guru/springframework/spring7authserver/config/SecurityConfig.java#L108-L124)

| Exécution | Réglages attendus |
|---|---|
| IntelliJ en local | Auth Server sur `9000`. Resource Server sur `8080` avec H2 ou `8081` avec `localmysql`. En l’absence de la variable, Postman et Swagger gardent leurs réglages OAuth actuels. |
| GitHub Actions | Secret `AUTH_E2E_CLIENT_SECRET` dans l’environnement `issue69-e2e` du dépôt `spring-7-rest-mvc` autorisé pour `exp-issue69-codex`. Le job exige une valeur avant de lancer le serveur et la transmet aux étapes de démarrage et de test. |

Le secret sert à `oidc-client` pour obtenir un jeton. Le Resource Server valide le JWT avec les clés publiques de l’émetteur. Les requêtes, les rapports Maven et les journaux de CI doivent garder confidentiels le secret, les en-têtes d’authentification et le JWT.

## 2. Démarrer le serveur dans un workflow dédié

1. Déclencher le workflow E2E sur les pushs pertinents de `exp-issue69-codex`. Le build Maven habituel conserve ses propres filtres.
2. Avec Java 25, récupérer le SHA épinglé de `spring-7-auth-server-jt` et construire son JAR avec son wrapper Maven. Construire le JAR dans une étape dédiée. Le script de démarrage pourra servir au #62.
3. Démarrer le JAR sur `localhost:9000`. Attendre, avec un délai maximal, les métadonnées OpenID et les clés publiques qu’elles annoncent. Signaler un arrêt du processus ou une attente expirée avant de lancer le test.
4. Lancer le test sur le même runner. Arrêter le processus du serveur en fin de job, y compris si le test échoue.

Un job supplémentaire dans `build.yml` aurait partagé les filtres du build. Le workflow dédié permet au futur #62 de déclencher un scénario sur une modification sous `postman/**`. Un démarrage piloté par le test Java aurait compliqué la réutilisation directe de cette étape depuis Postman.

## 3. Prouver le parcours sur un vrai port

Créer `BeerOAuthE2E` avec `RestTestClient`, H2 et le filtre de sécurité de l’API. Spring Boot démarre l’API sur un port aléatoire pour ce scénario.

1. Appeler `GET /api/v1/beer` sans jeton. Réponse attendue **401**.
2. Demander un jeton à l’Auth Server via `client_credentials`, le flux dans lequel le client OAuth s’authentifie lui-même. Vérifier la présence du jeton dans la réponse.
3. Répéter le même GET avec le JWT. Réponse attendue **200** et une liste de bières non vide.

Le workflow sélectionnera explicitement `BeerOAuthE2E` dans Maven. Son nom est hors des motifs `*Test` et `*IT` utilisés par le build normal. Cette convention suffit pour un scénario et évite un nouveau profil Maven.

## 4. Critères de réussite

- [ ] Le serveur d’autorisation utilise les réglages actuels en local lorsque la variable d’environnement est absente.
- [ ] Le build Maven normal passe sans serveur d’autorisation sur le port `9000`.
- [ ] Le job E2E démarre le serveur, constate qu’il est prêt et termine le scénario avec les réponses attendues sur le même commit.
- [ ] Une configuration de secret manquante échoue avant le démarrage. Les messages, rapports et journaux publiés gardent la valeur du secret et les jetons confidentiels.
- [ ] Les résultats et le lien du run GitHub Actions correspondant au commit testé sont disponibles depuis le ticket #69.
