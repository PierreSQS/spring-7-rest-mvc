package guru.springframework.spring7restmvc.services;

import guru.springframework.spring7restmvc.mappers.CustomerMapper;
import guru.springframework.spring7restmvc.model.CustomerDTO;
import guru.springframework.spring7restmvc.repositories.CustomerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Created by jt, Spring Framework Guru.
 * Modified by Pierrot on 05-12-2026
 */
@Service
@RequiredArgsConstructor
public class CustomerServiceJPA implements CustomerService {
    private final CustomerRepository customerRepository;
    private final CustomerMapper customerMapper;

    @Override
    public Optional<CustomerDTO> getCustomerById(UUID uuid) {
        return customerRepository.findById(uuid).map(customerMapper::customerToCustomerDto);
    }

    @Override
    public List<CustomerDTO> getAllCustomers() {
        return customerRepository.findAll().stream()
                .map(customerMapper::customerToCustomerDto)
                .toList();
    }

    @Override
    public CustomerDTO saveNewCustomer(CustomerDTO customer) {
        return customerMapper.customerToCustomerDto(customerRepository
                .save(customerMapper.customerDtoToCustomer(customer)));
    }

    @Transactional
    @Override
    public Optional<CustomerDTO> updateCustomerById(UUID customerId, CustomerDTO customer) {
        return customerRepository.findById(customerId).map(foundCustomer -> {
            customerMapper.updateCustomerFromDto(customer, foundCustomer);
            return customerMapper.customerToCustomerDto(customerRepository.save(foundCustomer));
        });
    }

    @Override
    public boolean deleteCustomerById(UUID customerId) {
        return customerRepository.findById(customerId).map(foundCustomer -> {
            customerRepository.delete(foundCustomer);
            return true;
        }).orElse(false);
    }

    // The patching itself lives in CustomerMapper.patchCustomerFromDto: MapStruct copies every field
    // the request carries and skips the null ones. JT's version copied only the name, by hand, so a
    // PATCH of the email answered 204 but changed nothing
    // (JT-Origin/103-rel-persisting-relationships, CustomerServiceJPA).
    @Transactional
    @Override
    public Optional<CustomerDTO> patchCustomerById(UUID customerId, CustomerDTO customer) {
        return customerRepository.findById(customerId).map(foundCustomer -> {
            customerMapper.patchCustomerFromDto(customer, foundCustomer);
            return customerMapper.customerToCustomerDto(customerRepository.save(foundCustomer));
        });
    }
}
