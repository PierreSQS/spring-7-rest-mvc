# Section 41 · Tester l'API avec REST Assured et le contrat OpenAPI

**Branches :** `132-restassured-swagger-validation-jt-sb412` @ [`993de2a3`](https://github.com/PierreSQS/spring-7-rest-mvc/commit/993de2a3) et `133-restassured-val-whitelist-jt-sb412` @ [`c38a94a7`](https://github.com/PierreSQS/spring-7-rest-mvc/commit/c38a94a7) · **Section / Chapitres :** Sec41_Chap374 à Sec41_Chap378

**Contexte :** la Section 41 ajoute un test qui appelle l'application Spring Boot `spring-7-rest-mvc` **sur un vrai port HTTP**, avec la bibliothèque **REST Assured**, puis compare la réponse reçue au **contrat OpenAPI** du projet à l'aide du validateur d'Atlassian. Cinq leçons, cinq étapes : les dépendances, le premier appel, la sécurité, la validation, puis le *whitelist*. Un seul fichier de test porte toute la section : `src/test/java/guru/springframework/spring7restmvc/controller/BeerControllerRestAssuredTest.java`.

Les douze commits de la section se répartissent en **cinq commits de code**, décrits ci-dessous, et sept commits `-X` qui mettent `CLAUDE.md` et `.claude/rules/testing.md` à jour au fil des leçons.

Deux conventions du projet servent ici :

- un commit **`-NOK`** est volontairement rouge : la leçon suivante le répare. Deux des cinq commits de code sont dans ce cas ;
- un commit **`-X`** est un ajout personnel, absent de la leçon de JT.

---

## 1. Les deux bibliothèques de test, avec leurs versions écrites à la main

**Le problème :** le fichier `pom.xml` ne connaissait ni REST Assured, la bibliothèque qui écrit un appel HTTP sous la forme `given() … when() … then()`, ni le validateur d'Atlassian, qui compare une réponse HTTP à un contrat OpenAPI. Spring Boot 4 **ne gère plus la version de REST Assured** dans sa liste de versions (son *BOM*, le fichier qui dit « pour cette bibliothèque, prends telle version »). Sans numéro de version écrit à la main, Maven refuse donc la dépendance.

**Ce qui a changé** ([`4ba28703`](https://github.com/PierreSQS/spring-7-rest-mvc/commit/4ba28703), Sec41_Chap374), dans `pom.xml` :

```diff
         <dependency>
             <groupId>org.springframework.boot</groupId>
             <artifactId>spring-boot-starter-security-test</artifactId>
             <scope>test</scope>
         </dependency>
+        <dependency>
+            <groupId>io.rest-assured</groupId>
+            <artifactId>rest-assured</artifactId>
+            <version>6.3.0</version>
+            <scope>test</scope>
+        </dependency>
+        <dependency>
+            <groupId>com.atlassian.oai</groupId>
+            <artifactId>openapi-request-validator-restassured</artifactId>
+            <version>3.0.0</version>
+            <scope>test</scope>
+        </dependency>
```

**Pourquoi :** `6.3.0` est la dernière version stable de REST Assured 6 (JT utilise `6.0.0`). Le validateur `3.0.0` a été construit, lui, contre REST Assured `5.5.7` : comme la version `6.3.0` est déclarée **directement** dans le `pom.xml`, c'est elle que Maven garde, et le validateur fonctionne avec elle.

Une variante existait, montrée par la documentation du validateur : le module `spring-mock-mvc` de REST Assured, avec sa classe `RestAssuredMockMvc`, qui pilote `MockMvc` **sans ouvrir de port**. Elle a été écartée pour deux raisons : la seule version disponible était `7.0.0-RC1`, une *release candidate* (version non définitive), et le but de la leçon est justement l'appel réseau réel, comme chez JT.

---

## 2. Le premier appel sur un vrai port : 401

**Le problème :** tous les tests de contrôleur du projet passent par `MockMvc`, qui appelle le contrôleur **sans réseau** : aucun test ne prouvait que l'application répond vraiment sur un port.

**Ce qui a changé** ([`b2a54aa4`](https://github.com/PierreSQS/spring-7-rest-mvc/commit/b2a54aa4), Sec41_Chap375-NOK) : la classe `BeerControllerRestAssuredTest` est créée.

```java
@SpringBootTest(webEnvironment =  SpringBootTest.WebEnvironment.RANDOM_PORT)
public class BeerControllerRestAssuredTest {

    @LocalServerPort
    Integer localPort;

    @BeforeEach
    void setUp() {
        RestAssured.baseURI = "http://localhost";
        RestAssured.port = localPort;
    }

    @Test
    void testListBeers() {
        given().contentType("application/json")
                .when()
                .get("/api/v1/beer")
                .then()
                .statusCode(200);
    }
}
```

`RANDOM_PORT` demande à Spring Boot de démarrer un vrai serveur sur un port libre, que `@LocalServerPort` injecte dans le champ `localPort`. Les deux lignes de `setUp()` disent à REST Assured où appeler.

**Pourquoi :** le commit est **rouge et assumé** (`-NOK`). L'application est un serveur de ressources OAuth2 : tout appel sans jeton reçoit `401`. Or `given()` n'envoie aucun jeton, et le test attend `200`. La leçon suivante traite précisément ce point.

---

## 3. La sécurité coupée pour ce seul test

**Le problème :** le `401` du commit précédent. Le test a besoin d'atteindre le contrôleur sans jeton, **sans** pour autant désarmer la sécurité du reste de l'application ni des autres tests.

**Ce qui a changé** ([`70e3e9b1`](https://github.com/PierreSQS/spring-7-rest-mvc/commit/70e3e9b1), Sec41_Chap376) — deux fichiers.

Dans `src/main/java/guru/springframework/spring7restmvc/config/SpringSecConfig.java`, la configuration de sécurité est désactivée quand le profil `test` est actif :

```diff
+@Profile("!test")
 @Configuration
 @EnableWebSecurity
 public class SpringSecConfig {
```

Et la classe de test apporte sa propre chaîne de filtres, qui autorise tout :

<table>
<tr><th>Avant</th><th>Après</th></tr>
<tr>
<td>

```diff
-@SpringBootTest(webEnvironment = RANDOM_PORT)
 public class BeerControllerRestAssuredTest {

     @LocalServerPort
     Integer localPort;
```

</td>
<td>

```diff
+@ActiveProfiles("test")
+@SpringBootTest(webEnvironment = RANDOM_PORT)
+@Import(BeerControllerRestAssuredTest.TestSecurityConfig.class)
+@ComponentScan(basePackages = {"guru.springframework.spring7restmvc"})
 public class BeerControllerRestAssuredTest {
+    @Configuration
+    static class TestSecurityConfig {
+        @Bean
+        public SecurityFilterChain filterChain(HttpSecurity http) {
+            http.authorizeHttpRequests(authorize ->
+                    authorize.anyRequest().permitAll());
+            return http.build();
+        }
+    }
 
     @LocalServerPort
     Integer localPort;
```

</td>
</tr>
</table>

Le commit suivant ([`7446a837`](https://github.com/PierreSQS/spring-7-rest-mvc/commit/7446a837), Sec41_Chap376-X) ajoute au-dessus de ces annotations un commentaire qui explique pourquoi **les deux** sont nécessaires.

**Pourquoi :** la classe de configuration `TestSecurityConfig` est **imbriquée** dans la classe de test, donc son `permitAll` ne vaut que pour cette classe. Mais une configuration imbriquée a un effet de bord : Spring Boot arrête de chercher la classe `Spring7RestMvcApplication`. `@Import` fait importer la classe de test elle-même comme classe de configuration ; du coup son `@ComponentScan` est exécuté, et il retrouve `Spring7RestMvcApplication`. C'est la **règle R31** de [`docs/regles-a-retenir.md`](regles-a-retenir.md).

**Preuve :** retirer `@Import` ou `@ComponentScan` fait échouer le démarrage du contexte avec *Unable to start web server*, chacune ayant été retirée à son tour.

---

## 4. La réponse comparée au contrat OpenAPI : les dates échouent

**Le problème :** `statusCode(200)` ne prouve qu'une chose, le code de retour. Rien ne vérifiait que le **corps** de la réponse respecte le contrat OpenAPI que le projet publie, ce même contrat que la construction Maven écrit dans `target/oa3.yml`.

**Ce qui a changé** ([`cce372c6`](https://github.com/PierreSQS/spring-7-rest-mvc/commit/cce372c6), Sec41_Chap377-NOK) : une copie du contrat est déposée dans `src/test/resources/oa3.yml` (390 lignes), et le test l'applique sous forme de **filtre** — un objet que REST Assured fait traverser à chaque appel, et qui peut l'examiner :

```diff
+    OpenApiValidationFilter validationFilter = new OpenApiValidationFilter(OpenApiInteractionValidator
+            .createForSpecificationUrl("oa3.yml")
+            .build());
```

```diff
         given().contentType("application/json")
                 .when()
+                .filter(validationFilter)
                 .get("/api/v1/beer")
                 .then()
                 .statusCode(200);
```

**Pourquoi :** le contrat est la promesse faite aux clients de l'API. Un filtre la vérifie sur chaque appel, sans écrire une seule assertion de plus.

Et pourquoi une **copie** plutôt que le fichier généré : à ce chapitre, la classe s'appelle `BeerControllerRestAssuredTest` et c'est **Surefire** qui la lance, en phase `test`, alors que Maven n'écrit `target/oa3.yml` qu'en phase `integration-test`. Au moment où `BeerControllerRestAssuredTest` en a besoin, le fichier généré n'existe donc pas encore — d'où la copie `src/test/resources/oa3.yml`, qui est là, elle, avant que les tests démarrent.

Cette raison est tombée depuis : le ticket #70 a renommé la classe en `BeerControllerRestAssuredIT` ([`19e43f11`](https://github.com/PierreSQS/spring-7-rest-mvc/commit/19e43f11)), donc c'est **Failsafe** qui la lance, en phase `integration-test`, après `springdoc-openapi-maven-plugin` — déclaré avant `maven-failsafe-plugin` dans `pom.xml`, et Maven exécute les plugins d'une même phase dans leur ordre de déclaration. `target/oa3.yml` existe désormais quand `BeerControllerRestAssuredIT` démarre. La copie `src/test/resources/oa3.yml` reste en place, mais pour une autre raison : `BeerControllerRestAssuredIT` doit aussi pouvoir tourner **seul depuis l'IDE**, sans construction Maven, et là `target/oa3.yml` est absent — ou présent mais périmé, venu d'une construction précédente, auquel cas le test validerait contre un contrat dépassé en restant vert.

Le commit est rouge, et la raison est dans le contrat. Pour les champs `createdDate` et `updateDate`, `src/test/resources/oa3.yml` déclare :

```yaml
    BeerDTO:
      type: object
      properties:
        createdDate:
          type: string
          format: date-time
```

Or dans `src/main/java/guru/springframework/spring7restmvc/model/BeerDTO.java` ces deux champs sont des `LocalDateTime`, un type Java qui **ne porte aucun fuseau horaire**. Jackson les écrit donc sans décalage horaire, tandis que le format `date-time` du contrat en exige un. Le validateur signale l'écart sous la clé `validation.response.body.schema.format.date-time`.

**Deux pièges**, vérifiés tous les deux :

- **a.** `src/test/resources/oa3.yml` est une **copie faite à la main** de `target/oa3.yml`. Le jour où l'API change, la copie ne change pas : le test continue de valider contre un contrat périmé, et **rien n'avertit**. Le fichier porte la date de sa génération dans son champ `info.description` — c'est le seul indice.
- **b.** le validateur `3.0.0` **ne vérifie rien** de la sécurité déclarée dans le contrat. Deux raisons se cumulent : sa classe `SecurityValidator` ne lit que le `security:` d'une **opération** et s'arrête aussitôt quand il est absent, or celui du projet est **global** (ligne 12 du fichier `src/test/resources/oa3.yml`) ; et même lu, seuls les schémas `http` et `apiKey` sont traités, un schéma `oauth2` étant simplement ignoré. Un test qui passe ne dit donc rien de la sécurité de l'API.

---

## 5. Le *whitelist* rend le test vert

**Le problème :** le test est rouge sur une erreur que personne ne veut corriger dans cette leçon.

**Ce qui a changé** ([`9f013ee6`](https://github.com/PierreSQS/spring-7-rest-mvc/commit/9f013ee6), Sec41_Chap378) : une règle de *whitelist* — une liste d'erreurs qui ne comptent pas — est ajoutée au validateur.

```diff
     OpenApiValidationFilter validationFilter = new OpenApiValidationFilter(OpenApiInteractionValidator
             .createForSpecificationUrl("oa3.yml")
+            .withWhitelist(ValidationErrorsWhitelist.create()
+                    .withRule("ignore.date-time-format",
+                            messageHasKey("validation.response.body.schema.format.date-time")))
             .build());
```

`messageHasKey(...)` désigne l'erreur par sa clé, celle du chapitre précédent. Le nom `"ignore.date-time-format"` est une étiquette libre, choisie pour la lisibilité du rapport.

**Pourquoi :** le *whitelist* ne corrige rien, et c'est ce qu'il faut comprendre. L'API continue de renvoyer des dates sans fuseau horaire ; le validateur accepte simplement de **détourner le regard** sur ce point précis, tout en continuant de vérifier tout le reste du corps de la réponse. Deux autres sorties existaient — changer le type Java des deux champs, ou retirer le `format` du contrat — mais elles modifient l'API ou sa promesse, là où la leçon de JT veut montrer l'outil.

Le test est vert à partir de ce commit : c'est l'état d'arrivée de la Section 41.
