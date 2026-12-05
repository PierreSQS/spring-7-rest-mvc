package guru.springframework.spring7restmvc.controller;

import guru.springframework.spring7restmvc.entities.Beer;
import guru.springframework.spring7restmvc.mappers.BeerMapper;
import guru.springframework.spring7restmvc.model.BeerDTO;
import guru.springframework.spring7restmvc.model.BeerStyle;
import guru.springframework.spring7restmvc.repositories.BeerRepository;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsStringIgnoringCase;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Created by jt, Spring Framework Guru.
 * Modified by Pierrot on 05-12-2026
 */
@Slf4j
@SpringBootTest
@AutoConfigureMockMvc
class BeerControllerIT {

    /** What a request without paging parameters gets: {@code BeerServiceJPA.DEFAULT_PAGE_SIZE}. */
    private static final int DEFAULT_PAGE_SIZE = 25;

    /**
     * Search hits in the seeded data, assertable again now that the response is a page. They are higher
     * than in JT's lecture because the CSV encoding was repaired and the styles are mapped by keyword,
     * see {@code BootstrapData.beerStyleOf}.
     */
    private static final int BEERS_NAMED_IPA = 336;
    private static final int BEERS_OF_STYLE_IPA = 572;
    private static final int BEERS_NAMED_IPA_OF_STYLE_IPA = 324;

    /** Asked for explicitly where a test pages on purpose; different from the default above. */
    private static final int PAGE_SIZE = 50;

    @Autowired
    BeerController beerController;

    @Autowired
    BeerRepository beerRepository;

    @Autowired
    BeerMapper beerMapper;

    @Autowired
    JsonMapper jsonMapper;

    @Autowired
    MockMvc mockMvc;

    @Disabled("just for demo purposes")
    @Test
    void testUpdateBeerBadVersion() throws Exception {
        Beer beer = beerRepository.findAll().getFirst();

        BeerDTO beerDTO = beerMapper.beerToBeerDto(beer);

        beerDTO.setBeerName("Updated Name");

        MvcResult result = mockMvc.perform(put(BeerController.BEER_PATH_ID, beer.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(beerDTO)))
                .andExpect(status().isNoContent())
                .andDo(print())
                .andReturn();

        // a PUT answers 204 without a body, so log what is stored in the database instead
        Beer afterFirstPut = beerRepository.findById(beer.getId()).orElseThrow();
        log.info("### after PUT 1: status={} dto.version={} db.version={} db.name={}",
                result.getResponse().getStatus(), beerDTO.getVersion(),
                afterFirstPut.getVersion(), afterFirstPut.getBeerName());

        beerDTO.setBeerName("Updated Name 2");

        MvcResult result2 = mockMvc.perform(put(BeerController.BEER_PATH_ID, beer.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(beerDTO)))
                .andExpect(status().isNoContent())
                .andDo(print())
                .andReturn();

        // the stale dto.version was accepted: the second name overwrote the first (a lost update)
        Beer afterSecondPut = beerRepository.findById(beer.getId()).orElseThrow();
        log.info("### after PUT 2: status={} dto.version={} db.version={} db.name={}",
                result2.getResponse().getStatus(), beerDTO.getVersion(),
                afterSecondPut.getVersion(), afterSecondPut.getBeerName());
    }

    /**
     * The search finds far more beers than one page holds, so asking for the second page of 50 must
     * answer with exactly 50 of them - and with beers that match the search, not just any 50.
     */
    @Test
    void testListBeersByStyleAndNameShowInventoryTrue2() throws Exception {
        mockMvc.perform(get(BeerController.BEER_PATH)
                        .queryParam("beerName", "IPA")
                        .queryParam("beerStyle", BeerStyle.IPA.name())
                        .queryParam("showInventory", "true")
                        .queryParam("pageNumber", "2")
                        .queryParam("pageSize", String.valueOf(PAGE_SIZE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.size()").value(PAGE_SIZE))
                .andExpect(jsonPath("$.page.totalElements").value(BEERS_NAMED_IPA_OF_STYLE_IPA))
                .andExpect(jsonPath("$.content..beerName", everyItem(containsStringIgnoringCase("IPA"))))
                .andExpect(jsonPath("$.content..beerStyle", everyItem(is(BeerStyle.IPA.name()))))
                .andExpect(jsonPath("$.content..quantityOnHand", everyItem(notNullValue())));
    }

    /**
     * Counting the beers on a page does not prove that the right page was served: a search that ignored
     * {@code pageNumber} and always returned the first 50 would pass that check. This compares the two
     * pages, which is only meaningful now that the rows come back in a stable order.
     */
    @Test
    void testSecondPageHoldsOtherBeersThanTheFirst() {
        Page<BeerDTO> firstPage = beerController.listBeers("IPA", BeerStyle.IPA, true, 1, PAGE_SIZE);
        Page<BeerDTO> secondPage = beerController.listBeers("IPA", BeerStyle.IPA, true, 2, PAGE_SIZE);

        assertThat(firstPage.getContent()).hasSize(PAGE_SIZE);
        assertThat(secondPage.getContent()).hasSize(PAGE_SIZE);

        List<UUID> beersOfTheFirstPage = firstPage.getContent().stream().map(BeerDTO::getId).toList();

        assertThat(secondPage.getContent())
                .extracting(BeerDTO::getId)
                .doesNotContainAnyElementsOf(beersOfTheFirstPage);
    }

    @Test
    void testListBeersByStyleAndNameShowInventoryTrue() throws Exception {
        mockMvc.perform(get(BeerController.BEER_PATH)
                        .queryParam("beerName", "IPA")
                        .queryParam("beerStyle", BeerStyle.IPA.name())
                        .queryParam("showInventory", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.size()").value(DEFAULT_PAGE_SIZE))
                .andExpect(jsonPath("$.page.totalElements").value(BEERS_NAMED_IPA_OF_STYLE_IPA))
                .andExpect(jsonPath("$.content..beerName", everyItem(containsStringIgnoringCase("IPA"))))
                .andExpect(jsonPath("$.content..beerStyle", everyItem(is(BeerStyle.IPA.name()))))
                .andExpect(jsonPath("$.content..quantityOnHand", everyItem(notNullValue())));
    }

    @Test
    void testListBeersByStyleAndNameShowInventoryFalse() throws Exception {
        mockMvc.perform(get(BeerController.BEER_PATH)
                        .queryParam("beerName", "IPA")
                        .queryParam("beerStyle", BeerStyle.IPA.name())
                        .queryParam("showInventory", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.size()").value(DEFAULT_PAGE_SIZE))
                .andExpect(jsonPath("$.page.totalElements").value(BEERS_NAMED_IPA_OF_STYLE_IPA))
                .andExpect(jsonPath("$.content..beerName", everyItem(containsStringIgnoringCase("IPA"))))
                .andExpect(jsonPath("$.content..beerStyle", everyItem(is(BeerStyle.IPA.name()))))
                // showInventory=false keeps the field but empties it
                .andExpect(jsonPath("$.content..quantityOnHand", everyItem(nullValue())));
    }

    @Test
    void testListBeersByStyleAndName() throws Exception {
        mockMvc.perform(get(BeerController.BEER_PATH)
                        .queryParam("beerName", "IPA")
                        .queryParam("beerStyle", BeerStyle.IPA.name()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.size()").value(DEFAULT_PAGE_SIZE))
                .andExpect(jsonPath("$.page.totalElements").value(BEERS_NAMED_IPA_OF_STYLE_IPA))
                .andExpect(jsonPath("$.content..beerName", everyItem(containsStringIgnoringCase("IPA"))))
                .andExpect(jsonPath("$.content..beerStyle", everyItem(is(BeerStyle.IPA.name()))));
    }

    @Test
    void testListBeersByStyle() throws Exception {
        mockMvc.perform(get(BeerController.BEER_PATH)
                        .queryParam("beerStyle", BeerStyle.IPA.name()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.size()").value(DEFAULT_PAGE_SIZE))
                .andExpect(jsonPath("$.page.totalElements").value(BEERS_OF_STYLE_IPA))
                .andExpect(jsonPath("$.content..beerStyle", everyItem(is(BeerStyle.IPA.name()))));
    }

    @Test
    void testListBeersByName() throws Exception {
        mockMvc.perform(get(BeerController.BEER_PATH)
                        .queryParam("beerName", "IPA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.size()").value(DEFAULT_PAGE_SIZE))
                .andExpect(jsonPath("$.page.totalElements").value(BEERS_NAMED_IPA))
                .andExpect(jsonPath("$.content..beerName", everyItem(containsStringIgnoringCase("IPA"))));
    }

    @Test
    void testPatchBeerNameTooLong() throws Exception {
        Beer beer = getFirstBeer();

        // @Size(max = 50) on the entity and the column
        Map<String, Object> beerMap = Map.of("beerName", "N".repeat(51));

        mockMvc.perform(patch(BeerController.BEER_PATH_ID, beer.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(beerMap)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$[0].beerName")
                        .value("Beer name must not exceed 50 characters"));

        assertThat(getFirstBeer().getBeerName()).isEqualTo(beer.getBeerName());
    }

    @Transactional
    @Test
    void testPostBeerNameTooLong() throws Exception {
        // 1. a valid BeerDTO, except its name: 51 characters
        BeerDTO beerDTO = BeerDTO.builder()
                .beerStyle(BeerStyle.IPA)
                .upc("123456789012")
                .price(BigDecimal.TEN)
                .beerName("N".repeat(51))
                .build();

        // 2. POST it to BEER_PATH as JSON
        ResultActions perform = mockMvc.perform(post(BeerController.BEER_PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(beerDTO)));

        // 3. expect 400, and the body naming the field beerName with its message
        perform.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$[0].beerName")
                        .value("Beer name must not exceed 50 characters"));
    }

    @Test
    void testPatchBeerBlankName() throws Exception {
        Beer beer = getFirstBeer();

        // @NotBlank on the entity: an empty name is rejected instead of silently ignored
        mockMvc.perform(patch(BeerController.BEER_PATH_ID, beer.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(Map.of("beerName", " "))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$[0].beerName")
                        .value("Beer name must not be blank"));

        assertThat(getFirstBeer().getBeerName()).isEqualTo(beer.getBeerName());
    }

    @Test
    void testDeleteByIDNotFound() {
        UUID beerId = UUID.randomUUID();

        assertThatThrownBy(() -> beerController.deleteById(beerId))
                .isInstanceOf(NotFoundException.class);
    }

    @Transactional
    @Test
    void deleteByIdFound() {
        Beer beer = getFirstBeer();

        ResponseEntity<Void> responseEntity = beerController.deleteById(beer.getId());
        assertThat(responseEntity.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        assertThat(beerRepository.findById(beer.getId())).isEmpty();
    }

    @Test
    void testUpdateNotFound() {
        UUID beerId = UUID.randomUUID();
        BeerDTO beerDTO = BeerDTO.builder().build();

        assertThatThrownBy(() -> beerController.updateById(beerId, beerDTO))
                .isInstanceOf(NotFoundException.class);
    }

    @Transactional
    @Test
    void updateExistingBeer() {
        Beer beer = getFirstBeer();
        BeerDTO beerDTO = beerMapper.beerToBeerDto(beer);
        beerDTO.setId(null);
        beerDTO.setVersion(null);
        final String beerName = "UPDATED";
        beerDTO.setBeerName(beerName);

        ResponseEntity<Void> responseEntity = beerController.updateById(beer.getId(), beerDTO);
        assertThat(responseEntity.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        Beer updatedBeer = beerRepository.findById(beer.getId()).orElseThrow();
        assertThat(updatedBeer.getBeerName()).isEqualTo(beerName);
    }

    @Transactional
    @Test
    void saveNewBeerTest() {
        BeerDTO beerDTO = BeerDTO.builder()
                .beerName("New Beer")
                .build();

        ResponseEntity<Void> responseEntity = beerController.handlePost(beerDTO);

        assertThat(responseEntity.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        URI location = responseEntity.getHeaders().getLocation();
        assertThat(location).isNotNull();

        // the id is whatever follows BEER_PATH in the Location header.
        // Counting the parts of the URL instead would break as soon as the path changes.
        UUID savedUUID = UUID.fromString(
                location.getPath().substring(BeerController.BEER_PATH.length() + 1));

        assertThat(beerRepository.findById(savedUUID)).isPresent();
    }

    @Test
    void testBeerIdNotFound() {
        UUID beerId = UUID.randomUUID();

        assertThatThrownBy(() -> beerController.getBeerById(beerId))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void testGetById() {
        Beer beer = getFirstBeer();

        BeerDTO dto = beerController.getBeerById(beer.getId());

        assertThat(dto.getId()).isEqualTo(beer.getId());
    }

    @Test
    void testListBeers() {
        Page<BeerDTO> page = beerController.listBeers(null, null, false, null, null);

        // one page of the default size, and the page knows how many beers exist in total
        assertThat(page.getContent()).hasSize(DEFAULT_PAGE_SIZE);
        assertThat(page.getTotalElements()).isEqualTo(beerRepository.count());
    }

    /**
     * The stock is hidden on the DTOs the client gets, never on the entities. This test runs inside a
     * transaction, so the beers stay managed: were the field emptied on them, Hibernate would take it
     * for a change and write the nulls to the database.
     */
    @Transactional
    @Test
    void testListBeersWithoutInventoryKeepsTheStockInTheDatabase() {
        Page<BeerDTO> page = beerController.listBeers(null, null, false, null, null);

        assertThat(page.getContent())
                .isNotEmpty()
                .allSatisfy(dto -> assertThat(dto.getQuantityOnHand()).isNull());

        List<UUID> shownBeers = page.getContent().stream().map(BeerDTO::getId).toList();
        beerRepository.flush();

        assertThat(beerRepository.findAllById(shownBeers))
                .hasSameSizeAs(shownBeers)
                .allSatisfy(beer -> assertThat(beer.getQuantityOnHand()).isNotNull());
    }

    @Transactional
    @Test
    void testEmptyList() {
        beerRepository.deleteAll();
        Page<BeerDTO> page = beerController.listBeers(null, null, false, null, null);

        assertThat(page).isEmpty();
    }

    private Beer getFirstBeer() {
        return beerRepository.findAll().getFirst();
    }
}
