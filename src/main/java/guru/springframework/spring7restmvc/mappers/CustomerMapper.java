package guru.springframework.spring7restmvc.mappers;

import guru.springframework.spring7restmvc.entities.Customer;
import guru.springframework.spring7restmvc.model.CustomerDTO;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

/**
 * Created by jt, Spring Framework Guru.
 * Modified by Pierrot on 05-12-2026
 */
@Mapper
public interface CustomerMapper {

    // the DTO carries no orders; they are never set from a request body
    @Mapping(target = "beerOrders", ignore = true)
    Customer customerDtoToCustomer(CustomerDTO dto);

    CustomerDTO customerToCustomerDto(Customer customer);

    /**
     * Copies the fields a PATCH request carries onto an existing customer: MapStruct generates one
     * null check per property ({@code IGNORE}), so a new field needs no change in the service.
     * <p>
     * Never taken from the request body: the id (the customer was loaded by the id in the URL), the
     * version and the two dates (Hibernate maintains them), and the orders (the DTO has no such field).
     */
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "version", ignore = true)
    @Mapping(target = "createdDate", ignore = true)
    @Mapping(target = "updateDate", ignore = true)
    @Mapping(target = "beerOrders", ignore = true)
    void patchCustomerFromDto(CustomerDTO dto, @MappingTarget Customer customer);

    /**
     * Copies a PUT request onto an existing customer: the request replaces the whole customer, so a
     * field it leaves out becomes {@code null} (no {@code IGNORE} here, unlike the PATCH above). A new
     * field is copied too, with no change in the service.
     * <p>
     * Never taken from the request body: the id (the customer was loaded by the id in the URL), the
     * version and the two dates (Hibernate maintains them), and the orders (the DTO has no such field).
     */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "version", ignore = true)
    @Mapping(target = "createdDate", ignore = true)
    @Mapping(target = "updateDate", ignore = true)
    @Mapping(target = "beerOrders", ignore = true)
    void updateCustomerFromDto(CustomerDTO dto, @MappingTarget Customer customer);

}
