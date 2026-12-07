# Repository guide

Guidance for Claude Code and Codex when working on this repository. Codex reads this file
directly; Claude Code reads it through the `@AGENTS.md` import in `CLAUDE.md`.

---

## 1. Project at a glance

A beer and customer REST API built alongside John Thompson's **Spring Framework 6: Beginner to Guru** course on Udemy.

| Area | Reference |
|---|---|
| Runtime | Java 25, Spring Boot 4.1, Spring Framework 7 |
| Persistence / JSON | Hibernate 7, Jackson 3 |
| Libraries | Spring Data JPA, MapStruct, Lombok, Flyway |
| Root package | `guru.springframework.spring7restmvc` |
| Entry point | `Spring7RestMvcApplication` |
| Branches | One per lesson (e.g. `78-fly-add-column`), each created from the tip of the previous one; never merged into `master`, occasionally merged between lesson branches |
| Commits | Include the course section: `Sec11_Chap124-X: ...` |

### Documentation

| Kind | Naming | Rule |
|---|---|---|
| Lesson review | `secNN[-chapNNN]-<topic>-improvements.md` | A snapshot of one lecture: what JT did, what this project changed and why. It is **history**; it is not updated when later sections move on, and it says so at the top. |
| Topic page | `<topic>.md`, e.g. `service-layer-boundaries.md` | Explains a mechanism that outlives the lecture. Must describe the code as it is **today**. |

Never name a document after JT's branch index - it is his numbering, not the chapter number.

**When a change contradicts something a topic page or this guide states, correct it in the same commit.**

**Older lesson branches carry older copies of these files.** They are frozen and describe the code they
contain, so they are deliberately not back-ported; read the newest branch for current truth.

---

## 2. Build, test and run

Use **JDK 25** (`JAVA_HOME`) and the Maven wrapper, which pins **Maven 3.9.16**. Commands below use PowerShell; replace `.\mvnw.cmd` with `./mvnw` in a POSIX shell.

| Task | Command | Docker |
|---|---|---|
| Unit tests | `.\mvnw.cmd test` | No |
| One test class | `.\mvnw.cmd test "-Dtest=BeerControllerTest"` | No |
| One test method | `.\mvnw.cmd test "-Dtest=BeerControllerTest#testPatchBeer"` | No |
| Full verification | `.\mvnw.cmd clean verify` | Yes |
| One integration test class, plus unit tests | `.\mvnw.cmd verify "-Dit.test=MySqlIT"` | Yes |
| Build without integration tests | `.\mvnw.cmd verify -DskipITs` | No |
| Run with H2 | `.\mvnw.cmd spring-boot:run` | No |
| Run with Compose MySQL | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=localmysql"` | Yes |

No linter or formatter is configured.

**CI:** `.github/workflows/build.yml` runs `./mvnw -B verify` (unit and integration tests, Docker included) on every push, on every branch, except a push that changes only `docs/**` or `*.md` files. A green check on a commit means the whole suite passed.

---

## 3. Architecture and implementation rules

Beer and Customer follow the same structure:

```text
controller -> services -> repositories -> entities
                  |
               mappers <-> model (DTOs)
```

| Package | Responsibility | Rules to preserve |
|---|---|---|
| `controller` | REST endpoints returning `ResponseEntity` | Reuse path constants such as `BEER_PATH` (`/api/v1/beer`) and `BEER_PATH_ID`; tests reference them. Validate DTOs with `@Validated`. |
| `model` | API contracts: `BeerDTO`, `CustomerDTO` | Keep the Bean Validation annotations, and the constructor annotations Jackson 3 needs (see section 5). |
| `entities` | JPA models with persistence constraints | Use `@UuidGenerator` and `@JdbcTypeCode(SqlTypes.VARCHAR)` for UUIDs stored as `varchar(36)`. Store `BeerStyle` as `SMALLINT`, matching migrations. |
| `mappers` | MapStruct entity/DTO conversion | Generated mappers are Spring beans through `-Amapstruct.defaultComponentModel=spring`. |
| `repositories` | Spring Data JPA repositories | `BeerRepository`, `CustomerRepository`; plain `JpaRepository` interfaces, no custom implementations. The three beer finders take a `Pageable` and return `Page<Beer>`. |
| `services` | Resource operations | `BeerServiceJPA` and `CustomerServiceJPA` are the only implementations, so neither needs `@Primary`. Each controller test builds its sample DTOs in its own `@BeforeEach`. |
| `bootstrap` | Initial data via `BootstrapData` | The `CommandLineRunner` seeds 3 hand-written beers, then every row of `csvdata/beers.csv` (**2413 beers** in total), and 3 customers. It skips the beers when the table already holds 10 or more, and the customers when the table is not empty. |

**Paging and sorting** (`BeerServiceJPA.buildPageRequest`): the API counts pages from **1**, Spring Data from 0. Without parameters a request gets page 1 with **25** beers; `pageSize` is capped at **1000**; a `pageNumber` or `pageSize` below 1 is treated as missing, so `PageRequest.of` can never throw. Every page is sorted by `beerName` ascending, which keeps a beer from landing on two pages. `showInventory=false` empties `quantityOnHand` **on the DTOs**, never on the entities - see `docs/service-layer-boundaries.md`.

**Persistence:** keep `@Version` for optimistic locking. Let `@CreationTimestamp` and `@UpdateTimestamp` populate `createdDate` and `updateDate`; do not assign them manually. Open-in-view is disabled, and all collections - the `@OneToMany` sides `Customer.beerOrders`, `BeerOrder.beerOrderLines`, `Beer.beerOrderLines` and the `@ManyToMany` pair `Beer.categories` / `Category.beers` - are lazy (the JPA default): read them inside a transaction, or they throw `LazyInitializationException`. `Beer.categories` owns the join table `beer_category`; `Category.beers` is its `mappedBy` mirror (see `docs/relationship-owner-and-mirror.md`). Every table names its columns `created_date`, `update_date` and `version integer` - including `beer_order` and `beer_order_line` (`V3`), where JT uses `last_modified_date` and `version bigint`; map their entities to `updateDate` and `Integer version`, not to his `lastModifiedDate` / `Long`.

**Annotation processing:** `pom.xml` registers Lombok, lombok-mapstruct-binding and mapstruct-processor, with `-Amapstruct.defaultComponentModel=spring`, in both `default-compile` and `default-testCompile`. Keep the two executions identical: when they differ, IntelliJ splits main and test into two modules. MapStruct's version is pinned explicitly because Boot does not manage it.

### HTTP behavior

| Outcome | Response |
|---|---|
| `GET` on a list | a page object: `content` plus `size`, `number`, `totalElements`, `totalPages` under `page` (`@EnableSpringDataWebSupport(pageSerializationMode = VIA_DTO)` on the application class) |
| Successful POST | `201` with a `Location` header |
| Successful PUT / PATCH / DELETE | `204` |
| Missing entity | `NotFoundException`, annotated with `@ResponseStatus(404)` |
| Invalid request DTO | `CustomErrorController` (`@ControllerAdvice`) handles `MethodArgumentNotValidException`: `400` with a list of `{field: message}` maps |
| JPA transaction validation failure | `CustomErrorController` handles `TransactionSystemException`: `400` with a list of `{field: message}` maps, read from the root `ConstraintViolationException` (plain `400` if the root cause is something else) |

---

## 4. Topic rules in `.claude/rules/`

Two topics live in their own file. **Before answering about one of them, read its file**, even when no matching file is open:

| File | Topic | Loaded for |
|---|---|---|
| `.claude/rules/database.md` | H2 / Compose MySQL / Testcontainers profiles, Compose lifecycle, migration rule | `compose.yaml`, `.env.example`, `src/main/resources/**`, `MySqlIT.java` |
| `.claude/rules/testing.md` | test classes and their setup, seeded data, traps when writing a test, `MySqlIT` | `src/test/**` |

---

## 5. Gotchas

Traps of this stack (Boot 4.1 / Spring 7 / Hibernate 7 / Jackson 3 / Java 25). Check here before assuming an API behaves as in earlier versions.

| Topic | Rule |
|---|---|
| JSON | **Use `JsonMapper` (`tools.jackson.databind.json.JsonMapper`), never the old `ObjectMapper`.** Jackson 3 keeps `ObjectMapper` alive, but this codebase moved off it everywhere - do not reintroduce it, not even in a new test. |
| Jackson and Lombok | DTOs need `@NoArgsConstructor` and `@AllArgsConstructor` next to `@Builder`: Jackson 3 ignores Lombok's package-private builder constructor when deserializing. |
| Mockito as an agent | Both runners load Mockito through `-javaagent` (JAR path from the `dependency:properties` goal), since self-attaching is being phased out in newer JDKs. Each forks its own JVM, so **change JVM arguments only in the shared `test.jvm.argLine` property in `pom.xml`**. |
| Failsafe configuration | Version and execution goals come from the Spring Boot parent's `pluginManagement`; the pom only adds the plugin and its `argLine`. |
| Classpath files in a jar | Read a classpath resource through `Resource.getInputStream()`, never `getFile()`, `ResourceUtils.getFile()` or `new File(...)`: inside a jar it is an archive entry, not a file. **Tests never run from the jar, so a green build proves nothing** - see `docs/reading-classpath-files-from-a-jar.md`. |
| Version-specific claims | The stack is bleeding edge. Verify against the JARs in `~/.m2` or current docs instead of recalling an API, and prove behaviour by running the tests. |
