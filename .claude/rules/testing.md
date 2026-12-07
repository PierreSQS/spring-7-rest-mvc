---
paths:
  - "src/test/**/*"
---

# Testing conventions

Loaded with `AGENTS.md` when Claude reads or edits a file under `src/test/`. Moved out of `AGENTS.md` to keep the context of every session small.

## Assertions

**Always use AssertJ `assertThat`. Never use JUnit's `assertEquals` / `assertTrue` / `assertThrows`.**
Exceptions are asserted with `assertThatThrownBy(...)` (or `assertThatExceptionOfType(...)`),
**including the message** when the exception carries one, not only the type:

```java
assertThatThrownBy(() -> beerService.deleteById(id))
        .isInstanceOf(NotFoundException.class)
        .hasMessage("...");
```

On this branch the controllers throw `new NotFoundException()` without a message, so the existing
tests check the type only.

Inside MockMvc, `jsonPath(..., is(...))` (Hamcrest) is MockMvc's own matcher API and stays:
**MockMvc is the standard of this project** - decided after the `MockMvcTester` evaluation of issue #25.

## Test selection

| Test pattern | Setup | Runner | Docker |
|---|---|---|---|
| `*ControllerTest` | `@WebMvcTest` with `@MockitoBean` services | Surefire (`test`) | No |
| `*RepositoryTest`, `BootstrapDataTest` | `@DataJpaTest` | Surefire (`test`) | No |
| `*ControllerIT` | `@SpringBootTest` with H2 and `@AutoConfigureMockMvc`; both call the controller directly where that is simpler and through `MockMvc` where the JSON matters. Data-changing tests are `@Transactional` | Failsafe (`verify`) | No |
| `Spring7RestMvcApplicationTests` | `@SpringBootTest` context check | Surefire (`test`) | No |
| `MySqlIT` | `@DataJpaTest`, extends `MySqlContainerBase` | Failsafe (`verify`) | Yes |

Surefire selects `*Test` / `*Tests`; Failsafe selects `*IT`. `verify` runs unit tests first, then `BeerControllerIT`, `CustomerControllerIT` and `MySqlIT`.

The controller integration tests depend on the seeded data, but never on a hard-coded total: `testListBeers` compares the page's `totalElements` with `beerRepository.count()`, and `BootstrapDataTest` derives its count from the parsed CSV. The search counts **are** fixed constants - 336 beers named `IPA`, 572 of style `IPA`, 324 both - so a change to `beers.csv` or to `BootstrapData.beerStyleOf` makes `BeerControllerIT` fail on purpose.

## Traps when writing a test

| Topic | Rule |
|---|---|
| Mockito `@Captor` | Boot 4 no longer initializes `@Captor` fields, so a `@WebMvcTest` class using captors also needs `@ExtendWith(MockitoExtension.class)`. |
| `@Rollback` | Redundant: Spring rolls back `@Transactional` tests by default. Do not add it. |
| Test support modules | Boot 4 splits them (`spring-boot-starter-webmvc-test`, `-data-jpa-test`, ...), so `@WebMvcTest` and `@DataJpaTest` live under `org.springframework.boot.<module>.test.autoconfigure` - let the IDE resolve them rather than guessing. |

## MySQL integration tests

- Extend `MySqlContainerBase` in the test root package. It starts one `mysql:9.5` container per JVM, shared by subclasses and removed by Testcontainers' Ryuk at JVM exit.
- The base class activates `testcontainers` and supplies connection details through `@ServiceConnection`; no manual datasource wiring is needed.
- `repositories/MySqlIT` imports `BootstrapData` with `@Import` so the JPA slice seeds its data; it logs `### ... loaded` or `### ... Bootstrap skipped`. It also asserts that `beer_order` and `beer_order_line` use our column names (`update_date`, `version int`); a commented-out `testAllMigrationsApplied` documents why a Flyway state check would add nothing. It needs no `@AutoConfigureTestDatabase`: Boot 4.1's `NON_TEST` replacement policy retains the test-supplied datasource.
- **Missing Docker must fail these tests, not skip them.** Use `test` for checks without Docker, or explicitly opt out of integration tests with `-DskipITs`.
- Docker Compose is not involved in tests (`spring.docker.compose.skip.in-tests=true` by default).
