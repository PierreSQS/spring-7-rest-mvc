package guru.springframework.spring7restmvc.controller;

import guru.springframework.spring7restmvc.entities.Customer;
import guru.springframework.spring7restmvc.mappers.CustomerMapper;
import guru.springframework.spring7restmvc.model.CustomerDTO;
import guru.springframework.spring7restmvc.repositories.CustomerRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Modified by Pierrot on 05-12-2026
 */
@SpringBootTest
@AutoConfigureMockMvc
class CustomerControllerIT {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JsonMapper jsonMapper;

    @Autowired
    CustomerRepository customerRepository;

    @Autowired
    CustomerController customerController;

    @Autowired
    CustomerMapper customerMapper;

    @Transactional
    @Test
    void deleteByIdFound() {
        Customer customer = getFirstCustomer();

        ResponseEntity<Void> responseEntity = customerController.deleteCustomerById(customer.getId());
        assertThat(responseEntity.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        assertThat(customerRepository.findById(customer.getId())).isEmpty();
    }

    @Test
    void testDeleteNotFound() {
        UUID customerId = UUID.randomUUID();

        assertThatThrownBy(() -> customerController.deleteCustomerById(customerId))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void testUpdateNotFound() {
        UUID customerId = UUID.randomUUID();
        CustomerDTO customerDTO = CustomerDTO.builder().build();

        assertThatThrownBy(() -> customerController.updateCustomerByID(customerId, customerDTO))
                .isInstanceOf(NotFoundException.class);
    }

    @Transactional
    @Test
    void updateExistingCustomer() {
        Customer customer = getFirstCustomer();
        CustomerDTO customerDTO = customerMapper.customerToCustomerDto(customer);
        final String customerName = "UPDATED";
        final String customerEmail = "updated@example.com";
        customerDTO.setName(customerName);
        customerDTO.setEmail(customerEmail);

        ResponseEntity<Void> responseEntity = customerController.updateCustomerByID(customer.getId(), customerDTO);
        assertThat(responseEntity.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        Customer updatedCustomer = customerRepository.findById(customer.getId()).orElseThrow();
        assertThat(updatedCustomer.getName()).isEqualTo(customerName);
        assertThat(updatedCustomer.getEmail()).isEqualTo(customerEmail);
    }

    // a PUT replaces the whole customer: unlike a PATCH, an email it leaves out is cleared
    @Transactional
    @Test
    void updateExistingCustomerWithoutEmailClearsIt() {
        // 1. a customer with an email (the seeded ones have none)
        Customer customer = getFirstCustomer();
        customer.setEmail("old@example.com");
        customerRepository.saveAndFlush(customer);

        // 2. a PUT carrying a name but no email
        CustomerDTO customerDTO = CustomerDTO.builder()
                .name("UPDATED")
                .build();

        ResponseEntity<Void> responseEntity = customerController.updateCustomerByID(customer.getId(), customerDTO);
        assertThat(responseEntity.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        // 3. the email is gone
        Customer updatedCustomer = customerRepository.findById(customer.getId()).orElseThrow();
        assertThat(updatedCustomer.getName()).isEqualTo("UPDATED");
        assertThat(updatedCustomer.getEmail()).isNull();
    }

    @Test
    void testPatchNotFound() {
        UUID customerId = UUID.randomUUID();
        CustomerDTO customerDTO = CustomerDTO.builder().build();

        assertThatThrownBy(() -> customerController.patchCustomerById(customerId, customerDTO))
                .isInstanceOf(NotFoundException.class);
    }

    @Transactional
    @Test
    void patchExistingCustomerEmail() {
        Customer customer = getFirstCustomer();
        String originalName = customer.getName();
        final String customerEmail = "patched@example.com";
        CustomerDTO customerDTO = CustomerDTO.builder().email(customerEmail).build();

        ResponseEntity<Void> responseEntity = customerController.patchCustomerById(customer.getId(), customerDTO);
        assertThat(responseEntity.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        // PATCH only touches the fields it carries: the email changes, the name stays
        Customer patchedCustomer = customerRepository.findById(customer.getId()).orElseThrow();
        assertThat(patchedCustomer.getEmail()).isEqualTo(customerEmail);
        assertThat(patchedCustomer.getName()).isEqualTo(originalName);
    }

    @Transactional
    @Test
    void patchLeavesTheIdAndTheCreatedDateAlone() {
        Customer customer = getFirstCustomer();
        LocalDateTime createdDate = customer.getCreatedDate();
        CustomerDTO customerDTO = CustomerDTO.builder()
                .id(UUID.randomUUID())
                .createdDate(LocalDateTime.now().minusYears(1))
                .name("PATCHED")
                .build();

        customerController.patchCustomerById(customer.getId(), customerDTO);

        // the mapper ignores id, version and the timestamps, so a request body cannot overwrite them
        Customer patchedCustomer = customerRepository.findById(customer.getId()).orElseThrow();
        assertThat(patchedCustomer.getName()).isEqualTo("PATCHED");
        assertThat(patchedCustomer.getCreatedDate()).isEqualTo(createdDate);
        assertThat(customerRepository.findById(customerDTO.getId())).isEmpty();
    }

    @Test
    void testPatchCustomerBlankName() throws Exception {
        Customer customer = getFirstCustomer();

        // @NotBlank on the entity: an empty name is rejected instead of silently ignored
        mockMvc.perform(patch(CustomerController.CUSTOMER_PATH_ID, customer.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(Map.of("name", " "))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$[0].name").value("Customer name must not be blank"));

        assertThat(customerRepository.findById(customer.getId()).orElseThrow().getName())
                .isEqualTo(customer.getName());
    }

    @Transactional
    @Test
    void testPostCustomerEmailTooLong() throws Exception {
        // 1. a valid CustomerDTO, except its email: a well-formed address of 256 characters,
        //    so that only @Size refuses it (@Email allows at most 64 characters before the @)
        String email = "a".repeat(64) + "@" + "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(59) + ".com";
        CustomerDTO customerDTO = CustomerDTO.builder()
                .email(email)
                .name("POST").build();

        // 2. POST it to CUSTOMER_PATH as JSON
        ResultActions perform = mockMvc.perform(post(CustomerController.CUSTOMER_PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(customerDTO)));

        // 3. expect 400, and the body naming the field email with its message - the only error
        assertThat(email).hasSize(256);
        perform.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].email").value("Email must not exceed 255 characters"));
    }

    @Transactional
    @Test
    void saveNewCustomerTest() {
        CustomerDTO customerDTO = CustomerDTO.builder()
                .name("TEST")
                .build();

        ResponseEntity<Void> responseEntity = customerController.handlePost(customerDTO);

        assertThat(responseEntity.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        URI location = responseEntity.getHeaders().getLocation();
        assertThat(location).isNotNull();

        UUID savedUUID = UUID.fromString(
                location.getPath().substring(CustomerController.CUSTOMER_PATH.length() + 1));

        assertThat(customerRepository.findById(savedUUID)).isPresent();
    }

    @Transactional
    @Test
    void testListAllEmptyList() {
        customerRepository.deleteAll();
        List<CustomerDTO> dtos = customerController.listAllCustomers();

        assertThat(dtos).isEmpty();
    }

    @Test
    void testListAll() {
        List<CustomerDTO> dtos = customerController.listAllCustomers();

        assertThat(dtos).hasSize(3);
    }

    @Test
    void testGetByIdNotFound() {
        UUID customerId = UUID.randomUUID();

        assertThatThrownBy(() -> customerController.getCustomerById(customerId))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void testGetById() {
        Customer customer = getFirstCustomer();

        CustomerDTO customerDTO = customerController.getCustomerById(customer.getId());

        assertThat(customerDTO.getId()).isEqualTo(customer.getId());
    }

    private Customer getFirstCustomer() {
        return customerRepository.findAll().getFirst();
    }
}
