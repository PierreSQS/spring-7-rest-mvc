# Repository guide

Guidance for Claude Code when working on this repository.

---

## 1. Project at a glance

A beer and customer REST API built alongside John Thompson's **Spring Framework 6: Beginner to Guru** course on Udemy.

| Area | Reference |
|---|---|
| Runtime | Java 25, Spring Boot 4.1.2, Spring Framework 7.0, Spring Security 7.1 |
| Persistence / JSON | Hibernate 7.4, Jackson 3.1 |
| Libraries | Spring Data JPA, MapStruct 1.6.3, Lombok, Flyway, OAuth2 resource server, springdoc-openapi 3.2.0 (JT: 2.0.2; issues #26, #13); tests: REST Assured 6.3.0 (JT: 6.0.0) and Atlassian `openapi-request-validator-restassured` 3.0.0, versions written by hand because Boot 4 no longer manages REST Assured |
| Root package | `guru.springframework.spring7restmvc` |
| Entry point | `Spring7RestMvcApplication` |
| Branches | One per lesson, named after JT's branch plus a suffix: this one is `133-restassured-val-whitelist-jt-sb412` (Chap378, the last lesson of Section 41, JT's `133-restassured-val-whitelist`), created from `132-restassured-swagger-validation-jt-sb412` (Chap374 to Chap377, JT's `129` to `132`; 129 to 131 were local names, never pushed), itself from `128-springdoc-maven-plugin-jt-sb412` (the last branch of Section 40), itself from `127-springdoc-security-cfg-jt-sb412` and `126-springdoc-maven-jt-sb412`. On Udemy, each lecture's "Resources" menu links JT's start and end branches ("Starting Source", "Ending Source"). Branches are **never merged into `master`**: each documents an improved variant of JT's lecture (`-sbNNN` = Boot version). 126 was upgraded to Boot 4.1.2 and merged into 127 (issue #13). |
| Commits | Prefix with section and chapter: `Sec41_Chap378: ...`; `-X` for own additions, `-NOK` when tests are knowingly left red. `#N` in a message refers to GitHub issue N. **Udemy renumbers lectures silently**, so older prefixes can be off; they are kept as they are. Read on 2026-11-26: our `Sec40_Chap374/375/376` = Udemy 370/371/372, our `Sec38_Chap363/364` = Udemy 359/360. |
| Open work | GitHub issues of `PierreSQS/spring-7-rest-mvc` (label `sec41`); every `gh` command takes `-R PierreSQS/spring-7-rest-mvc`. |

### Documentation

| File | Content |
|---|---|
| `docs/procedures-tickets-et-ci.md` | How issues and the CI are handled on this branch (in French). |
| `docs/openapi-annotations-et-json.md` | Which OpenAPI annotation of `OpenApiConfig` produces which part of `/v3/api-docs`, and what Swagger UI does with it (in French). On branch **`notes`** (not here). |
| `docs/regles-a-retenir.md` | The project's rules (R1, R2, ...), in French. On branch **`notes`** (not here), moved from 125 (#38). |
| Lesson reviews | One snapshot per section, `docs/secNN[-chapNNN]-<topic>-improvements.md`. The five that exist (Sections 13 to 16) are on branch **`109-lock-demo-optimistic-sb411`**; none exists for Section 17 and later. New ones go to branch **`notes`** (issue #20). Each names the lesson branch + commit it describes and is never updated afterwards. |

**When a change contradicts something this guide states, correct it in the same commit.**
Older lesson branches carry older copies of this file; they describe their own code and are not back-ported.

---

## 2. Build, test and run

Use **JDK 25** (`JAVA_HOME`) and the Maven wrapper, which pins **Maven 3.9.16**. Commands below use Git Bash; in PowerShell replace `./mvnw` with `.\mvnw.cmd`.

| Task | Command | Docker |
|---|---|---|
| Unit tests | `./mvnw test` | No |
| One test class | `./mvnw test -Dtest=BeerControllerTest` | No |
| One test method | `./mvnw test -Dtest=BeerControllerTest#testPatchBeer` | No |
| Full verification | `./mvnw clean verify` | Yes |
| One integration test class, plus unit tests | `./mvnw verify -Dit.test=MySqlIT` | Yes |
| Build without integration tests (unit tests + jar) | `./mvnw verify -DskipITs` (also skips the start/generate/stop of `target/oa3.yml`, #55) | No |
| Unit tests + jar, same result | `./mvnw package` (stops before the integration phases) | No |
| Run with Compose MySQL | `./mvnw spring-boot:run` (profile `localmysql`, in the `spring-boot-maven-plugin` configuration of `pom.xml`) | Yes |
| Run with H2 | `./mvnw spring-boot:run -Dspring-boot.run.profiles=default` | No |

No linter or formatter is configured. Calling the running API needs a JWT from an authorization server on `http://localhost:9000` (see section 4).

**Before a commit, Pierrot runs the full suite in IntelliJ**; Claude may run single tests or classes.

**CI:** `.github/workflows/build.yml` runs `./mvnw -B verify` on every push, except pushes that change only `docs/**` or `*.md`. A green run on the pushed commit is the proof an issue is fixed. The manual trigger (`workflow_dispatch`) is commented out: GitHub only accepts it when the workflow is on the default branch, and `master` has none. To rerun, use "Re-run all jobs" on a run.

**OAuth E2E CI (#69):** On `exp-issue69-codex`, `.github/workflows/oauth-e2e.yml` starts the Auth Server on `localhost:9000`, waits up to 45 seconds for OpenID discovery and public signing keys, then explicitly runs `BeerOAuthE2E`. See `.claude/rules/testing.md` for the local command and prerequisites.

**Build info:** `spring-boot-maven-plugin` runs its `build-info` goal (`META-INF/build-info.properties`); `OpenApiConfig` reads it through `BuildProperties` (optional: `ObjectProvider`) and shows the build version as `info.x-build-version` of `/v3/api-docs` (#28) and, because Swagger UI ignores `x-` extensions, in `info.description` under the title (#42).

**OpenAPI document as a build artifact (Chap376):** `./mvnw verify` writes the contract to **`target/oa3.yml`**. The document only exists while the application runs, so `spring-boot-maven-plugin` starts it in `pre-integration-test` (`start`) and stops it in `post-integration-test` (`stop`), and `springdoc-openapi-maven-plugin` 1.6 fetches `/v3/api-docs.yaml` in between (`generate`, phase `integration-test`). The build starts the application with the **default profile (H2, no Docker)** on its own port **8099**, free of the 8080 (H2) and 8081 (`localmysql`) an application started by hand uses; the `start` goal adds `--spring.application.admin.enabled=true` itself, so no `jvmArguments` are needed. `failOnError` is `true`: a failed fetch fails the build instead of being only logged. The three executions take `<skip>${skipITs}</skip>` (property `skipITs`, `false` in `<properties>`), so `-DskipITs` skips them with the integration tests (#55). **If the build fails, Maven skips `stop` and the application keeps running** - `./mvnw spring-boot:stop` ends it.

---

## 3. Architecture and implementation rules

Beer and Customer follow the same structure:

```text
controller -> services -> repositories -> entities
                  |
               mappers <-> model (DTOs)
```

This branch is a **training branch**: most of the code is still JT's. Pierrot improves it by hand, issue by issue.
Do not fix JT's code on the side: name the problem, propose an issue, let him decide.

| Package | Responsibility | Rules to preserve |
|---|---|---|
| `config` | `SpringSecConfig`: the security filter chain; `OpenApiConfig`: OpenAPI documentation (oauth2CC Client Credentials scheme, #32, replacing bearerAuth from #27; build version, #28; servers 8080 and 8081 for the Swagger UI drop-down, #56, replacing the relative `/` of #54) | See section 4. `OpenApiConfig` only documents: it opens or protects nothing. `info.version` = `v1`, the version of the API contract, hand-written on purpose; the build version goes into `info.x-build-version` and `info.description` (shown by Swagger UI, #42). |
| `controller` | REST endpoints, `CustomErrorController`, `NotFoundException` | Reuse the path constants (`BEER_PATH` = `/api/v1/beer`, `BEER_PATH_ID`, `CUSTOMER_PATH`, `CUSTOMER_PATH_ID`); tests reference them. `@Validated` on POST and PUT, **not** on PATCH: a PATCH body may be partial. Writes return `ResponseEntity<Void>`. |
| `model` | `BeerDTO`, `CustomerDTO`, `BeerStyle`, `BeerCSVRecord` | Keep the Bean Validation annotations (`BeerDTO`: `beerName`, `upc` `@NotBlank`; `beerStyle`, `price` `@NotNull`. `CustomerDTO`: `name` `@NotBlank`, `email` optional, `@Size(1..255)` when present) and the Jackson annotations (section 6). |
| `entities` | `Beer`, `Customer`, `Category`, `BeerOrder`, `BeerOrderLine`, `BeerOrderShipment` | `@UuidGenerator` + `@JdbcTypeCode(SqlTypes.CHAR)` for UUIDs stored as `varchar(36)`. `BeerStyle` as `SMALLINT`. A field initializer used with `@Builder` needs `@Builder.Default`. |
| `mappers` | MapStruct entity/DTO conversion | Spring beans through `-Amapstruct.defaultComponentModel=spring`. DTO -> entity ignores what belongs to the database (`id`, `version`, dates, collections; rule R1). Update and patch methods write into the loaded entity (`@MappingTarget`); patch skips `null` fields. |
| `repositories` | Spring Data JPA repositories | Plain `JpaRepository` interfaces. The three beer finders take a `Pageable` and return `Page<Beer>`. |
| `services` | Resource operations, CSV parsing | `BeerServiceJPA` and `CustomerServiceJPA` are the only implementations, so neither needs `@Primary`. JT's map-based `BeerServiceImpl` / `CustomerServiceImpl` were deleted with issue #8; each `@WebMvcTest` class builds its sample DTOs in its own `@BeforeEach`. `BeerCsvServiceImpl` parses `csvdata/beers.csv`. |
| `bootstrap` | `BootstrapData` (`CommandLineRunner`, `@Transactional`) | Seeds 3 beers when the table is empty, then every row of `csvdata/beers.csv` when it holds fewer than 10 (**2413 beers**), and 3 customers when that table is empty. |

**Paging and sorting** (`BeerServiceJPA.buildPageRequest`): the API counts pages from **1**, Spring Data from 0. Without parameters: page 1 with **25** beers; `pageSize` is capped at **1000**; a missing or `< 1` `pageNumber` gives page 1. Every page is sorted by `beerName` ascending.

**Persistence:** keep `@Version` (`Integer`). `@CreationTimestamp` / `@UpdateTimestamp` fill `createdDate` / `updateDate`; never set them by hand. All collections are lazy (JPA default). `Beer.categories` owns the join table `beer_category`; `Category.beers` is its `mappedBy` mirror. Every table uses `created_date`, `update_date` and `version integer` (`V6`, `V7`). `spring.jpa.open-in-view=false` (issue #10): the session closes as soon as the repository call returns (the services carry no `@Transactional`), so a lazy collection read afterwards throws `LazyInitializationException`. Safe today because controllers only receive DTOs without collections; a DTO that gains a collection must load it inside a transaction.

**Annotation processing:** Lombok, lombok-mapstruct-binding and mapstruct-processor are registered on `maven-compiler-plugin`. MapStruct's version (1.6.3) is pinned because Boot does not manage it.

### HTTP behavior

| Outcome | Response |
|---|---|
| No or invalid Bearer token | `401` for `GET`; `403` for writes (CSRF only ignored with a Bearer token) |
| springdoc URLs (`/v3/api-docs` and its sub-paths, `/v3/api-docs.yaml`, `/swagger-ui/index.html`) | `200` without a token. **Two patterns are needed and they are complementary:** `**` stands for whole path segments, so `/v3/api-docs/**` covers the base path and `/v3/api-docs/swagger-config` but not `/v3/api-docs.yaml`, while JT's `/v3/api-docs**` covers the `.yaml` but not the sub-path (Chap376, the Maven build got a `401`; rule R30) |
| `GET` on the beer list | a serialized Spring Data `Page` |
| `GET` on the customer list | a plain JSON array |
| Successful POST | `201` with a `Location` header |
| Successful PUT / PATCH / DELETE | `204` |
| Missing entity | `NotFoundException` (`@ResponseStatus(404)`) |
| Invalid request DTO (POST, PUT) | `MethodArgumentNotValidException` -> `400` with a list of `{field: message}` |
| Validation failure at commit (PATCH) | `TransactionSystemException` whose root cause is a `ConstraintViolationException` -> same `400` list; any other cause -> plain `400` |

---

## 4. Security

The API is an **OAuth2 resource server** (`spring-boot-starter-security-oauth2-resource-server`). `SpringSecConfig` (`@EnableWebSecurity`, `@Profile("!test")`: not loaded under the `test` profile, which only `BeerControllerRestAssuredTest` activates, Chap376 of Section 41) leaves the springdoc URLs open (Chap375) and requires authentication on every other request, validating JWTs:

```java
http.authorizeHttpRequests(authorize -> authorize
        .requestMatchers("/v3/api-docs/**", "/v3/api-docs.yaml", "/swagger-ui/**", "/swagger-ui.html").permitAll()
        .anyRequest().authenticated())
    .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()));
```

Rules are read top to bottom, first match wins: `anyRequest()` stays last.

| Detail | Behavior |
|---|---|
| `.jwt(...)` is mandatory | `oauth2ResourceServer(withDefaults())` alone fails at startup: *Jwt and Opaque Token are the only supported formats*. |
| Issuer | `spring.security.oauth2.resourceserver.jwt.issuer-uri=http://localhost:9000`. The `JwtDecoder` is created lazily, so the application and the tests start even when the authorization server is down. |
| CSRF | Ignored by the resource-server configurer for requests with a Bearer token; no `csrf(...)` configuration. |
| No security user | No `spring.security.user.*` properties. |
| Tests | Every `MockMvc` request carries `.with(BeerControllerTest.jwtRequestPostProcessor)`, a shared bare `jwt()` (`SecurityMockMvcRequestPostProcessors`). No claims or scopes are needed: the chain only checks `authenticated()`. `spring-security-test` comes through `spring-boot-starter-security-test` (test scope). **One exception:** `testCreateNewBeerWithRestTestClient` (#43) uses no post-processor, because `RestTestClient` takes none; it sends a real `Authorization: Bearer` header, accepted by a `@MockitoBean JwtDecoder`. |

---

## 5. Topic rules in `.claude/rules/`

Two topics live in their own file and load only when Claude works on matching files. **Read them before answering about their topic**, even when no such file is open:

| File | Topic | Loaded for |
|---|---|---|
| `.claude/rules/database.md` | H2 / Compose MySQL / `MySqlIT`, Compose lifecycle, migration rule | `compose.yaml`, `.env.example`, `src/main/resources/**`, `MySqlIT.java` |
| `.claude/rules/testing.md` | test classes and their setup, seeded data, flush/clear, `MySqlIT` | `src/test/**` |

### Assertions (always loaded)

**Always use AssertJ `assertThat`. Never use JUnit's `assertEquals` / `assertTrue` / `assertThrows`.**
Exceptions are asserted with `assertThatThrownBy(...)` (or `assertThatExceptionOfType(...)`),
**including the message**, not only the type:

```java
assertThatThrownBy(() -> beerService.deleteById(id))
        .isInstanceOf(NotFoundException.class)
        .hasMessage("...");
```

Inside MockMvc, `jsonPath(..., is(...))` (Hamcrest) is MockMvc's own matcher API and stays:
**MockMvc is the standard of this project** - decided after the `MockMvcTester` evaluation of
issue #25 (section 6).

---

## 6. Gotchas

Traps of this stack (Boot 4.1 / Spring 7 / Hibernate 7.4 / Jackson 3 / Java 25). Check here before assuming an API behaves as in earlier versions.

| Topic | Rule |
|---|---|
| JSON | **Use `JsonMapper` (`tools.jackson.databind.json.JsonMapper`), never `ObjectMapper`.** The tests moved off it; do not reintroduce it. Jackson 3 lives in `tools.jackson.*`, but its annotations (`@JsonProperty`, ...) keep the package `com.fasterxml.jackson.annotation`. |
| Jackson and Lombok | `BeerDTO` and `CustomerDTO` are deserialized **through the Lombok builder**: `@JsonDeserialize(builder = XDTO.XDTOBuilder.class)` plus `@JsonProperty` on every field (Lombok copies it onto the builder methods). A new DTO field needs its `@JsonProperty` too. |
| Mockito `@Captor` | Boot 4 no longer initializes `@Captor` fields: the `@WebMvcTest` classes using captors carry `@ExtendWith(MockitoExtension.class)`. |
| `@Rollback` | Redundant: Spring rolls back `@Transactional` tests by default. Do not add it. |
| Dirty checking | A managed entity that is modified is written at flush, without any `save()` (rule R22). Change DTOs, not entities, when the change must not reach the database (issue #22). |
| `@WebMvcTest` placeholders | The slice has no `PropertyPlaceholderAutoConfiguration`: an unresolvable `@Value("${...}")` silently keeps the raw text, where `@SpringBootTest` fails. A green `@WebMvcTest` proves nothing about properties (rule R11). |
| `StringUtils.hasText` | Not the same as `s != null && !s.isEmpty()`: `hasText` also refuses `"   "`. IDE assistants have silently swapped one for the other - check the diff. |
| Test support modules | Boot 4 splits them (`spring-boot-starter-webmvc-test`, `-data-jpa-test`, `-validation-test`), so `@WebMvcTest` and `@DataJpaTest` live under `org.springframework.boot.<module>.test.autoconfigure` - let the IDE resolve them. |
| Plugin versions | Managed by the Boot parent (no version in `pom.xml`). Surefire and Failsafe start the JVM with Mockito as a Java agent (`argLine`, `-Xshare:off`): no "Mockito is currently self-attaching" warning (issue #13). |
| devtools and H2 | On a stop without profile, a `WARN` says devtools' `inMemoryDatabaseShutdownExecutor` found H2 "already closed". **Harmless, kept on purpose (#18):** devtools' `SHUTDOWN` succeeds, then Hikari calls `clearWarnings()` on the connection whose session `SHUTDOWN` just closed. The message's `DB_CLOSE_ON_EXIT=FALSE` hint does not apply: Boot's generated H2 URL already has it. The `localmysql` driver line exists for the opposite trap (#16, `.claude/rules/database.md`). |
| `build-info.properties` | Written by Maven (`build-info` goal, phase `generate-resources`), so every `./mvnw` phase run has it. **An IntelliJ rebuild compiles without Maven and wipes it**: no `BuildProperties` bean. Production code takes that bean through `ObjectProvider` (the application still starts), and `SpringSecConfigIT.testApiDocsShowBuildVersion` is then skipped by an AssertJ `assumeThat`, never red. |
| Container credentials | `MYSQL_USER`, `MYSQL_PASSWORD`, `MYSQL_DATABASE` only apply to an **empty** volume (`.claude/rules/database.md`). |
| `MockMvcTester` | Evaluated on `testListBeers` (#25): `BeerControllerTest` holds the two writings of the same test, `testListBeersWithMockMvc` and `testListBeersWithMockMvcTester`, on the same page of 2 beers. **Decision: `MockMvc` stays the standard**; the pair is kept as the reference of what the alternative looks like. New controller tests are written with `MockMvc` and its `jsonPath(..., is(...))`. |
| `RestTestClient` | Evaluated on `testCreateNewBeer` (#43), `spring-test` 7.0: a **client**, bound here to the `MockMvc` bean. It takes no `RequestPostProcessor`, so `jwt()` is unusable: a write needs a real `Authorization: Bearer` header plus a stubbed `JwtDecoder`. **This is what `jwt()` hides:** it authenticates **and** waives CSRF, which Spring Security does for any Bearer-carrying request. `MockMvc` stays the standard; end-to-end on a real port is #44. |
